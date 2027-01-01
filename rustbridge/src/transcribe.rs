//! Voice messages to text on the phone, with tinyasr (`rustbridge/tinyasr`). Nothing here uses the
//! network: the app downloads the models and hands over their paths.
//!
//! The app calls everything here from one thread of its own (`VoiceTranscriber.kt`). That thread is
//! kept on the phone's fast cores, and the extra threads tinyasr starts from it stay there too.

use std::path::Path;

use jni::JNIEnv;
use jni::objects::{JObject, JShortArray, JString};
use jni::sys::{jlong, jstring};
use tinyasr::lid::{Mode, Model as LanguageModel};
use tinyasr::{DEFAULT_BEAM, Models, Transcription, Word};

/// More threads than this don't make it faster, and leave nothing for the screen.
const MAX_THREADS: usize = 4;
/// Below this the quick language check is repeated the slow, more exact way.
const SURE: f32 = 0.9;
/// How much a chat or contact name counts when a word could be heard as one (tinyasr's advice for titles).
const NAME_WEIGHT: f32 = 2.0;

/// The cores to use, given each core's speed: the ones close to the fastest. Steps wait for their
/// slowest part, so adding slow cores makes it slower.
fn fast_cores(speeds: &[u64]) -> Vec<usize> {
    let max = speeds.iter().copied().max().unwrap_or(0);
    if max == 0 {
        return Vec::new();
    }
    (0..speeds.len()).filter(|&i| speeds[i] * 10 >= max * 9).collect()
}

#[cfg(any(target_os = "android", target_os = "linux"))]
fn core_speeds() -> Vec<u64> {
    let read = |file: &str| -> Vec<u64> {
        (0..64)
            .map_while(|i| std::fs::read_to_string(format!("/sys/devices/system/cpu/cpu{i}/{file}")).ok())
            .map(|s| s.trim().parse().unwrap_or(0))
            .collect()
    };
    let capacity = read("cpu_capacity");
    if capacity.is_empty() { read("cpufreq/cpuinfo_max_freq") } else { capacity }
}

/// Keeps the calling thread on the fast cores. Returns how many threads to use.
#[cfg(any(target_os = "android", target_os = "linux"))]
fn use_fast_cores() -> usize {
    let cores = fast_cores(&core_speeds());
    if cores.is_empty() {
        return std::thread::available_parallelism().map_or(1, |n| (n.get() / 2).clamp(1, MAX_THREADS));
    }
    // SAFETY: a zeroed cpu_set_t is an empty set, the indexes are below 64, and 0 means this thread.
    unsafe {
        let mut set: libc::cpu_set_t = std::mem::zeroed();
        for &core in &cores {
            libc::CPU_SET(core, &mut set);
        }
        // If the phone says no, it still works, only slower.
        libc::sched_setaffinity(0, std::mem::size_of::<libc::cpu_set_t>(), &set);
    }
    cores.len().min(MAX_THREADS)
}

#[cfg(not(any(target_os = "android", target_os = "linux")))]
fn use_fast_cores() -> usize {
    1
}

fn load(asr: &Path, vad: &Path, paragraphs: &Path) -> Result<Models, String> {
    let threads = use_fast_cores();
    let mut models = Models::load_file(asr, vad)?;
    models.set_threads(threads);
    // Only for line breaks in long messages, so go on without it if it can't be read.
    if let Err(e) = models.set_para_file(Some(paragraphs)) {
        log::warn!("transcribe: no paragraphs: {e}");
    }
    Ok(models)
}

/// Adds words to the text: spaces between them, except where the language has none.
fn append(text: &mut String, words: &[Word]) {
    for w in words {
        if w.text.trim().is_empty() {
            // a line or paragraph break
            if !text.is_empty() && !text.ends_with('\n') {
                text.push_str(&w.text);
            }
            continue;
        }
        if !w.join && !text.is_empty() && !text.ends_with('\n') {
            text.push(' ');
        }
        text.push_str(&w.text);
    }
}

/// Turns a recording into text. `read` gives the next stretch of 16 kHz mono sound, or None at the
/// end; `on_text` gets the text so far and says whether to go on. None: it was stopped.
fn run<E: From<String>>(
    models: &Models,
    lang: &str,
    names: &[&str],
    mut read: impl FnMut() -> Result<Option<Vec<f32>>, E>,
    mut on_text: impl FnMut(&str) -> Result<bool, E>,
) -> Result<Option<String>, E> {
    use_fast_cores();
    let mut t = Transcription::new(models, lang, DEFAULT_BEAM)?;
    let names: Vec<(&str, f32)> = names.iter().map(|n| (*n, NAME_WEIGHT)).collect();
    t.set_context(&names, 0.0);
    let mut text = String::new();
    loop {
        let more = read()?;
        match &more {
            Some(pcm) => t.push(pcm),
            None => t.finish(),
        }
        while let Some(words) = t.next() {
            append(&mut text, &words);
            if !on_text(text.trim())? {
                return Ok(None);
            }
        }
        if more.is_none() {
            return Ok(Some(text.trim().to_string()));
        }
    }
}

/// The likeliest languages of a recording among `candidates`, best first. Empty: nobody speaks.
fn languages(lid: &LanguageModel, pcm: &[f32], candidates: &[&str]) -> Vec<(String, f32)> {
    let speech = lid.speech(pcm).unwrap_or_else(|| pcm.to_vec());
    if speech.is_empty() {
        return Vec::new();
    }
    let guess = |mode| {
        let probs = lid.restrict(&lid.predict_parallel(&speech, mode), candidates);
        lid.top(&probs, 5).into_iter().map(|(l, p)| (l.to_string(), p)).collect::<Vec<_>>()
    };
    let quick = guess(Mode::Fast);
    if quick.first().is_some_and(|(_, p)| *p >= SURE) { quick } else { guess(Mode::Exact) }
}

fn load_languages(lid: &Path, vad: &Path) -> Result<LanguageModel, String> {
    let threads = use_fast_cores();
    let mut model = LanguageModel::from_file(lid)?;
    model.set_vad(&std::fs::read(vad).map_err(|e| e.to_string())?)?;
    model.set_threads(threads);
    Ok(model)
}

fn to_f32(pcm: &[i16]) -> Vec<f32> {
    pcm.iter().map(|&s| f32::from(s) / 32768.0).collect()
}

// ---- JNI: com.wa.bridge.whatsbridge.VoiceTranscriber

enum Fail {
    /// The app's own code threw; that exception goes on to the caller.
    Jni(jni::errors::Error),
    Message(String),
}

impl From<jni::errors::Error> for Fail {
    fn from(e: jni::errors::Error) -> Self {
        Fail::Jni(e)
    }
}

impl From<String> for Fail {
    fn from(e: String) -> Self {
        Fail::Message(e)
    }
}

fn throw(env: &mut JNIEnv, fail: Fail) {
    if env.exception_check().unwrap_or(false) {
        return;
    }
    let message = match fail {
        Fail::Jni(e) => e.to_string(),
        Fail::Message(m) => m,
    };
    let _ = env.throw_new("java/lang/IllegalStateException", message);
}

fn string(env: &mut JNIEnv, s: &JString) -> Result<String, Fail> {
    Ok(env.get_string(s)?.into())
}

fn samples(env: &mut JNIEnv, pcm: &JShortArray) -> Result<Vec<f32>, Fail> {
    let mut buf = vec![0i16; env.get_array_length(pcm)? as usize];
    env.get_short_array_region(pcm, 0, &mut buf)?;
    Ok(to_f32(&buf))
}

/// Loads the models. The result is for `nativeTranscribe`, until `nativeClose`.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_wa_bridge_whatsbridge_VoiceTranscriber_nativeOpen<'a>(
    mut env: JNIEnv<'a>,
    _this: JObject<'a>,
    asr: JString<'a>,
    vad: JString<'a>,
    paragraphs: JString<'a>,
) -> jlong {
    crate::init_android_logger();
    let mut open = || -> Result<jlong, Fail> {
        let (asr, vad, par) = (string(&mut env, &asr)?, string(&mut env, &vad)?, string(&mut env, &paragraphs)?);
        let models = load(Path::new(&asr), Path::new(&vad), Path::new(&par))?;
        Ok(Box::into_raw(Box::new(models)) as jlong)
    };
    match open() {
        Ok(handle) => handle,
        Err(e) => {
            throw(&mut env, e);
            0
        }
    }
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_com_wa_bridge_whatsbridge_VoiceTranscriber_nativeClose<'a>(
    _env: JNIEnv<'a>,
    _this: JObject<'a>,
    handle: jlong,
) {
    if handle != 0 {
        // SAFETY: made by nativeOpen; the app closes it once, on the thread that uses it.
        drop(unsafe { Box::from_raw(handle as *mut Models) });
    }
}

/// `names`: chat and contact names, one per line. `io` is a `VoiceTranscriber.Io`. Returns null when stopped.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_wa_bridge_whatsbridge_VoiceTranscriber_nativeTranscribe<'a>(
    mut env: JNIEnv<'a>,
    _this: JObject<'a>,
    handle: jlong,
    lang: JString<'a>,
    names: JString<'a>,
    io: JObject<'a>,
) -> jstring {
    let result = transcribe(&mut env, handle, &lang, &names, &io);
    match result {
        Ok(Some(text)) => match env.new_string(text) {
            Ok(s) => s.into_raw(),
            Err(e) => {
                throw(&mut env, e.into());
                std::ptr::null_mut()
            }
        },
        Ok(None) => std::ptr::null_mut(),
        Err(e) => {
            throw(&mut env, e);
            std::ptr::null_mut()
        }
    }
}

fn transcribe(
    env: &mut JNIEnv,
    handle: jlong,
    lang: &JString,
    names: &JString,
    io: &JObject,
) -> Result<Option<String>, Fail> {
    if handle == 0 {
        return Err(Fail::Message("transcribe: no model loaded".into()));
    }
    // SAFETY: made by nativeOpen and not closed yet; only this thread uses it.
    let models = unsafe { &*(handle as *const Models) };
    let (lang, names) = (string(env, lang)?, string(env, names)?);
    let names: Vec<&str> = names.lines().map(str::trim).filter(|n| !n.is_empty()).collect();
    let env = std::cell::RefCell::new(env);
    run(
        models,
        &lang,
        &names,
        || {
            let env = &mut **env.borrow_mut();
            let pcm = JShortArray::from(env.call_method(io, "read", "()[S", &[])?.l()?);
            if pcm.is_null() {
                return Ok(None);
            }
            let out = samples(env, &pcm)?;
            env.delete_local_ref(pcm)?;
            Ok(Some(out))
        },
        |text| {
            let env = &mut **env.borrow_mut();
            let text = env.new_string(text)?;
            let go_on = env.call_method(io, "onText", "(Ljava/lang/String;)Z", &[(&text).into()])?.z()?;
            env.delete_local_ref(text)?;
            Ok(go_on)
        },
    )
}

/// The likeliest languages among `candidates` (codes with commas between), as `ur=0.812,hi=0.154`.
#[unsafe(no_mangle)]
pub extern "system" fn Java_com_wa_bridge_whatsbridge_VoiceTranscriber_nativeDetect<'a>(
    mut env: JNIEnv<'a>,
    _this: JObject<'a>,
    lid: JString<'a>,
    vad: JString<'a>,
    candidates: JString<'a>,
    pcm: JShortArray<'a>,
) -> jstring {
    let mut detect = || -> Result<jstring, Fail> {
        let (lid, vad) = (string(&mut env, &lid)?, string(&mut env, &vad)?);
        let candidates = string(&mut env, &candidates)?;
        let candidates: Vec<&str> = candidates.split(',').collect();
        let pcm = samples(&mut env, &pcm)?;
        let model = load_languages(Path::new(&lid), Path::new(&vad))?;
        let found: Vec<String> =
            languages(&model, &pcm, &candidates).iter().map(|(l, p)| format!("{l}={p:.3}")).collect();
        Ok(env.new_string(found.join(","))?.into_raw())
    };
    match detect() {
        Ok(s) => s,
        Err(e) => {
            throw(&mut env, e);
            std::ptr::null_mut()
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::path::PathBuf;

    fn word(text: &str, join: bool) -> Word {
        Word { text: text.into(), start: 0.0, end: 0.0, join }
    }

    #[test]
    fn words_are_joined_as_the_language_writes_them() {
        let mut text = String::new();
        append(&mut text, &[word("\n", false), word("Hello", false), word("there.", false)]);
        append(&mut text, &[word("\n\n", false), word("Next", false)]);
        assert_eq!(text, "Hello there.\n\nNext");

        let mut chinese = String::new();
        append(&mut chinese, &[word("你", true), word("好", true)]);
        assert_eq!(chinese, "你好");
    }

    #[test]
    fn only_the_fast_cores_are_used() {
        // four slow and four fast cores
        assert_eq!(fast_cores(&[250, 250, 250, 250, 1024, 1024, 1024, 1024]), [4, 5, 6, 7]);
        // one very fast core
        assert_eq!(fast_cores(&[300, 300, 300, 700, 700, 700, 700, 1024]), [7]);
        assert_eq!(fast_cores(&[]), Vec::<usize>::new());
        assert_eq!(fast_cores(&[0, 0]), Vec::<usize>::new());
    }

    /// 16-bit mono WAV samples.
    fn wav(path: &Path) -> Vec<f32> {
        let b = std::fs::read(path).unwrap();
        let data = b.windows(4).position(|w| w == b"data").unwrap() + 8;
        to_f32(&b[data..].chunks_exact(2).map(|c| i16::from_le_bytes([c[0], c[1]])).collect::<Vec<_>>())
    }

    /// Runs the real models on real speech. CI downloads them first (`WUPP_TRANSCRIBE_MODELS`).
    #[test]
    #[ignore = "needs the models"]
    fn real_speech_becomes_text() {
        let dir = PathBuf::from(std::env::var("WUPP_TRANSCRIBE_MODELS").expect("WUPP_TRANSCRIBE_MODELS"));
        let vad = dir.join("silero_vad.onnx");
        let speech = wav(&dir.join("speech.wav"));

        let lid = load_languages(&dir.join("tinylid.bin"), &vad).unwrap();
        let found = languages(&lid, &speech, &["en", "ur", "hi", "es", "ar", "fr", "de"]);
        println!("languages: {found:?}");
        assert_eq!(found[0].0, "en");
        assert!(languages(&lid, &vec![0.0; 32_000], &["en", "ur"]).is_empty());

        // The app's own list: a model file, what it calls the language, and what the detector calls it.
        let list = std::fs::read_to_string(dir.join("languages.tsv")).unwrap();
        let list: Vec<Vec<&str>> = list.lines().map(|l| l.split('\t').collect()).collect();
        for row in &list {
            let known = lid.restrict(&vec![1.0; lid.languages().len()], &[row[2]]);
            assert!(known.contains(&0.0), "the detector doesn't know {}", row[2]);
        }
        let files: std::collections::BTreeSet<&str> = list.iter().map(|r| r[0]).collect();
        assert!(!files.is_empty());
        for name in files {
            let models = load(&dir.join(name), &vad, &dir.join("tinypar.tpar")).unwrap();
            println!("{name}: {:?}", models.langs());
            for row in list.iter().filter(|r| r[0] == name) {
                assert!(models.langs().contains(&row[1]), "{name} doesn't know {}", row[1]);
            }
            if name != "en-ru-uk.tzf" {
                continue;
            }
            let mut chunks = speech.chunks(16_000);
            let mut updates = 0;
            let started = std::time::Instant::now();
            let text = run::<String>(
                &models,
                "en",
                &["Kennedy"],
                || Ok(chunks.next().map(<[f32]>::to_vec)),
                |_| {
                    updates += 1;
                    Ok(true)
                },
            )
            .unwrap()
            .unwrap();
            println!("{:.1} s of speech in {:.2?}: {text}", speech.len() as f32 / 16_000.0, started.elapsed());
            let plain = text.to_lowercase();
            assert!(plain.contains("ask not what your country can do for you"), "{text}");
            assert!(plain.contains("what you can do for your country"), "{text}");
            assert!(updates > 0);

            // stopped by the app
            let mut chunks = speech.chunks(16_000);
            let stopped = run::<String>(&models, "en", &[], || Ok(chunks.next().map(<[f32]>::to_vec)), |_| Ok(false));
            assert_eq!(stopped, Ok(None));
            // nobody speaks
            let mut quiet = Some(vec![0.0; 48_000]);
            assert_eq!(run::<String>(&models, "en", &[], || Ok(quiet.take()), |_| Ok(true)), Ok(Some(String::new())));
        }
    }
}
