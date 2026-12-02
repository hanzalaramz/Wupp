use std::path::Path;
use std::time::Instant;

use nnnoiseless::DenoiseState;
use sonora::config::{
    AdaptiveDigital, EchoCanceller, FixedDigital, GainController2, HighPassFilter,
    NoiseSuppression, NoiseSuppressionLevel, TransparentModeType,
};
use sonora::{AudioProcessing, Config, StreamConfig};

#[cfg(target_pointer_width = "64")]
use df::tract::{DfParams, DfTract, ReduceMask, RuntimeParams};
#[cfg(target_pointer_width = "64")]
use ndarray::{ArrayView2, ArrayViewMut2};

pub(crate) const VOIP_SAMPLE_RATE_HZ: u32 = 16_000;
pub(crate) const VOIP_SUBFRAME_SAMPLES: usize = 160; // 10 ms at 16 kHz mono
const NEURAL_SUBFRAME_SAMPLES: usize = 480; // 10 ms at 48 kHz mono (exact 3x of 160)

// Matches CallSoundboardInjector gains in Kotlin so post-APM emoji mixing
// preserves the exact loudness balance between voice and soundboard effects.
const SOUNDBOARD_VOICE_GAIN: f32 = 0.78;
const SOUNDBOARD_EFFECT_GAIN: f32 = 0.88;

// If 5 consecutive 60 ms frames exceed 36 ms of DeepFilterNet inference time
// (60% of the real-time budget), fall back cleanly to nnnoiseless so audio never stutters.
#[cfg(target_pointer_width = "64")]
const DEEPFILTER_BUDGET_MS_PER_60MS: u128 = 36;
#[cfg(target_pointer_width = "64")]
const DEEPFILTER_MAX_SLOW_STREAK: u8 = 5;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub(crate) enum NoiseSuppressionEngine {
    WebRtcStandard = 0,
    RnNoise = 1,
    DeepFilterNet = 2,
}

impl NoiseSuppressionEngine {
    pub(crate) fn from_code(code: i32) -> Self {
        match code {
            1 => Self::RnNoise,
            2 => Self::DeepFilterNet,
            _ => Self::WebRtcStandard,
        }
    }

    pub(crate) fn to_code(self) -> i32 {
        self as i32
    }
}

pub(crate) fn is_deep_filter_supported() -> bool {
    cfg!(target_pointer_width = "64")
}

/// Exact 3:1 streaming resampler (16 kHz <-> 48 kHz) using a 15-tap linear-phase
/// Hann-windowed sinc low-pass FIR filter. Zero heap allocations per frame and
/// continuous history across 10 ms subframes so there are no boundary clicks.
struct Resampler16To48 {
    up_phases: [[f32; 5]; 3],
    down_taps: [f32; 15],
    up_hist: [f32; 4],
    down_hist: [f32; 14],
}

impl Resampler16To48 {
    fn new() -> Self {
        // Cutoff ~7.2 kHz at 48 kHz (0.15 * fs), well below 8 kHz Nyquist of 16 kHz.
        let mut raw = [0.0f32; 15];
        let fc = 0.15f64;
        let center = 7.0f64;
        let mut sum = 0.0f64;
        for (i, slot) in raw.iter_mut().enumerate() {
            let n = i as f64 - center;
            let sinc = if n.abs() < 1e-9 {
                2.0 * fc
            } else {
                let x = std::f64::consts::PI * 2.0 * fc * n;
                (x.sin() / x) * (2.0 * fc)
            };
            let win = 0.5 * (1.0 + (std::f64::consts::PI * n / 8.0).cos());
            let val = sinc * win;
            *slot = val as f32;
            sum += val;
        }
        let mut down_taps = [0.0f32; 15];
        for i in 0..15 {
            down_taps[i] = (raw[i] as f64 / sum) as f32;
        }

        // Normalize each polyphase branch to exact unit DC gain (zero DC ripple).
        let mut up_phases = [[0.0f32; 5]; 3];
        for p in 0..3 {
            let mut psum = 0.0f32;
            for k in 0..5 {
                let v = down_taps[k * 3 + p];
                up_phases[p][k] = v;
                psum += v;
            }
            if psum.abs() > 1e-6 {
                for k in 0..5 {
                    up_phases[p][k] /= psum;
                }
            }
        }

        Self {
            up_phases,
            down_taps,
            up_hist: [0.0; 4],
            down_hist: [0.0; 14],
        }
    }

    fn reset(&mut self) {
        self.up_hist = [0.0; 4];
        self.down_hist = [0.0; 14];
    }

    /// Upsamples 160 samples (16 kHz) into 480 samples (48 kHz) in `f32`.
    fn upsample_10ms(&mut self, input_16k: &[i16], scale: f32, out_48k: &mut [f32; NEURAL_SUBFRAME_SAMPLES]) {
        debug_assert_eq!(input_16k.len(), VOIP_SUBFRAME_SAMPLES);
        let mut ext = [0.0f32; 4 + VOIP_SUBFRAME_SAMPLES];
        ext[..4].copy_from_slice(&self.up_hist);
        for (i, &s) in input_16k.iter().enumerate() {
            ext[4 + i] = (s as f32) * scale;
        }

        for n in 0..VOIP_SUBFRAME_SAMPLES {
            let base = n + 4;
            for p in 0..3 {
                let taps = &self.up_phases[p];
                let mut acc = 0.0f32;
                for k in 0..5 {
                    acc += taps[k] * ext[base - k];
                }
                out_48k[n * 3 + p] = acc;
            }
        }

        self.up_hist.copy_from_slice(&ext[VOIP_SUBFRAME_SAMPLES..]);
    }

    /// Downsamples 480 samples (48 kHz) into 160 samples (16 kHz) in `i16`.
    fn downsample_10ms(&mut self, input_48k: &[f32; NEURAL_SUBFRAME_SAMPLES], scale: f32, out_16k: &mut [i16]) {
        debug_assert_eq!(out_16k.len(), VOIP_SUBFRAME_SAMPLES);
        let mut ext = [0.0f32; 14 + NEURAL_SUBFRAME_SAMPLES];
        ext[..14].copy_from_slice(&self.down_hist);
        ext[14..].copy_from_slice(input_48k);

        for n in 0..VOIP_SUBFRAME_SAMPLES {
            let base = n * 3 + 14;
            let mut acc = 0.0f32;
            for j in 0..15 {
                acc += self.down_taps[j] * ext[base - j];
            }
            out_16k[n] = (acc * scale)
                .round()
                .clamp(i16::MIN as f32, i16::MAX as f32) as i16;
        }

        self.down_hist
            .copy_from_slice(&ext[NEURAL_SUBFRAME_SAMPLES..]);
    }
}

#[cfg(target_pointer_width = "64")]
enum DfCmd {
    Process {
        input: [f32; NEURAL_SUBFRAME_SAMPLES],
        reply: std::sync::mpsc::SyncSender<Option<[f32; NEURAL_SUBFRAME_SAMPLES]>>,
    },
    Reset,
}

/// Owns a `DfTract` instance pinned to a single OS thread so `tract`'s internal `Rc`
/// state never crosses thread boundaries (100% safe, zero `unsafe` code).
#[cfg(target_pointer_width = "64")]
struct DeepFilterWorker {
    tx: std::sync::mpsc::SyncSender<DfCmd>,
}

#[cfg(target_pointer_width = "64")]
impl DeepFilterWorker {
    fn spawn(model_path: &str) -> Result<Self, String> {
        let path_owned = model_path.to_string();
        if path_owned.is_empty() || !Path::new(&path_owned).is_file() {
            return Err("DeepFilterNet model file not found".to_string());
        }
        let (init_tx, init_rx) = std::sync::mpsc::sync_channel::<Result<(), String>>(1);
        let (cmd_tx, cmd_rx) = std::sync::mpsc::sync_channel::<DfCmd>(2);

        std::thread::Builder::new()
            .name("wupp-df3".to_string())
            .spawn(move || {
                let mut model = match try_load_deep_filter(&path_owned) {
                    Ok(m) => {
                        let _ = init_tx.send(Ok(()));
                        m
                    }
                    Err(e) => {
                        let _ = init_tx.send(Err(e));
                        return;
                    }
                };
                let mut out_buf = [0.0f32; NEURAL_SUBFRAME_SAMPLES];
                while let Ok(cmd) = cmd_rx.recv() {
                    match cmd {
                        DfCmd::Process { input, reply } => {
                            let ok = match (
                                ArrayView2::from_shape((1, NEURAL_SUBFRAME_SAMPLES), &input),
                                ArrayViewMut2::from_shape(
                                    (1, NEURAL_SUBFRAME_SAMPLES),
                                    &mut out_buf,
                                ),
                            ) {
                                (Ok(in_view), Ok(out_view)) => {
                                    model.process(in_view, out_view).is_ok()
                                }
                                _ => false,
                            };
                            let _ = reply.send(if ok { Some(out_buf) } else { None });
                        }
                        DfCmd::Reset => {
                            if let Ok(fresh) = try_load_deep_filter(&path_owned) {
                                model = fresh;
                            }
                        }
                    }
                }
            })
            .map_err(|e| format!("failed to spawn DeepFilterNet thread: {e}"))?;

        match init_rx.recv() {
            Ok(Ok(())) => Ok(Self { tx: cmd_tx }),
            Ok(Err(e)) => Err(e),
            Err(_) => Err("DeepFilterNet worker exited during init".to_string()),
        }
    }

    fn process_frame(
        &self,
        input: [f32; NEURAL_SUBFRAME_SAMPLES],
    ) -> Option<[f32; NEURAL_SUBFRAME_SAMPLES]> {
        let (reply_tx, reply_rx) = std::sync::mpsc::sync_channel(1);
        self.tx
            .send(DfCmd::Process {
                input,
                reply: reply_tx,
            })
            .ok()?;
        reply_rx.recv().ok().flatten()
    }

    fn reset(&self) {
        let _ = self.tx.try_send(DfCmd::Reset);
    }
}

enum NeuralDenoiser {
    None,
    RnNoise(Box<DenoiseState<'static>>),
    #[cfg(target_pointer_width = "64")]
    DeepFilter {
        worker: DeepFilterWorker,
        slow_streak: u8,
    },
}

fn build_aec_apm(enable_webrtc_ns: bool) -> AudioProcessing {
    let config = Config {
        high_pass_filter: Some(HighPassFilter::default()),
        echo_canceller: Some(EchoCanceller {
            enforce_high_pass_filtering: true,
            transparent_mode: TransparentModeType::Hmm,
        }),
        noise_suppression: if enable_webrtc_ns {
            Some(NoiseSuppression {
                level: NoiseSuppressionLevel::Moderate,
                analyze_linear_aec_output_when_available: true,
            })
        } else {
            None
        },
        ..Config::default()
    };

    let stream_cfg = StreamConfig::new(VOIP_SAMPLE_RATE_HZ, 1);
    AudioProcessing::builder()
        .config(config)
        .capture_config(stream_cfg)
        .render_config(stream_cfg)
        .build()
}

fn build_agc_apm() -> AudioProcessing {
    let config = Config {
        gain_controller2: Some(GainController2 {
            fixed_digital: FixedDigital::default(),
            adaptive_digital: Some(AdaptiveDigital::default()),
            input_volume_controller: false,
        }),
        ..Config::default()
    };

    let stream_cfg = StreamConfig::new(VOIP_SAMPLE_RATE_HZ, 1);
    AudioProcessing::builder()
        .config(config)
        .capture_config(stream_cfg)
        .render_config(stream_cfg)
        .build()
}

#[cfg(target_pointer_width = "64")]
fn try_load_deep_filter(model_path: &str) -> Result<Box<DfTract>, String> {
    let path = Path::new(model_path);
    if model_path.is_empty() || !path.is_file() {
        return Err("DeepFilterNet model file not found".to_string());
    }
    let df_params = DfParams::new(path.to_path_buf())
        .map_err(|e| format!("failed to read DeepFilterNet tarball: {e}"))?;
    let runtime_params = RuntimeParams::default_with_ch(1)
        .with_post_filter(0.02)
        .with_mask_reduce(ReduceMask::NONE);
    let tract = DfTract::new(df_params, &runtime_params)
        .map_err(|e| format!("failed to initialize DeepFilterNet3 runtime: {e:#}"))?;
    Ok(Box::new(tract))
}

/// Pure-Rust VoIP audio DSP chain for a single call:
/// `HPF + AEC3` -> `Neural Denoiser (DeepFilterNet3 / nnnoiseless) or WebRTC NS` -> `AGC2`.
/// Audio Emojis are mixed afterward via `mix_soundboard_overlay`.
pub(crate) struct VoipAudioProcessor {
    aec_apm: AudioProcessing,
    agc_apm: AudioProcessing,
    neural: NeuralDenoiser,
    resampler: Resampler16To48,
    render_scratch: [i16; VOIP_SUBFRAME_SAMPLES],
    stage_scratch: [i16; VOIP_SUBFRAME_SAMPLES],
    neural_in: [f32; NEURAL_SUBFRAME_SAMPLES],
    neural_out: [f32; NEURAL_SUBFRAME_SAMPLES],
}

impl VoipAudioProcessor {
    pub(crate) fn new() -> Self {
        Self::with_engine(NoiseSuppressionEngine::WebRtcStandard, None)
    }

    pub(crate) fn with_engine(
        requested: NoiseSuppressionEngine,
        deep_filter_model_path: Option<&str>,
    ) -> Self {
        let neural = match requested {
            NoiseSuppressionEngine::WebRtcStandard => NeuralDenoiser::None,
            NoiseSuppressionEngine::RnNoise => NeuralDenoiser::RnNoise(DenoiseState::new()),
            NoiseSuppressionEngine::DeepFilterNet => {
                #[cfg(target_pointer_width = "64")]
                {
                    if let Some(path) = deep_filter_model_path {
                        match DeepFilterWorker::spawn(path) {
                            Ok(worker) => {
                                log::info!("VoIP audio DSP initialized with DeepFilterNet3");
                                NeuralDenoiser::DeepFilter {
                                    worker,
                                    slow_streak: 0,
                                }
                            }
                            Err(err) => {
                                log::warn!(
                                    "DeepFilterNet3 unavailable ({err}), falling back to nnnoiseless"
                                );
                                NeuralDenoiser::RnNoise(DenoiseState::new())
                            }
                        }
                    } else {
                        NeuralDenoiser::RnNoise(DenoiseState::new())
                    }
                }
                #[cfg(not(target_pointer_width = "64"))]
                {
                    let _ = deep_filter_model_path;
                    NeuralDenoiser::RnNoise(DenoiseState::new())
                }
            }
        };

        let enable_webrtc_ns = matches!(neural, NeuralDenoiser::None);
        Self {
            aec_apm: build_aec_apm(enable_webrtc_ns),
            agc_apm: build_agc_apm(),
            neural,
            resampler: Resampler16To48::new(),
            render_scratch: [0i16; VOIP_SUBFRAME_SAMPLES],
            stage_scratch: [0i16; VOIP_SUBFRAME_SAMPLES],
            neural_in: [0.0; NEURAL_SUBFRAME_SAMPLES],
            neural_out: [0.0; NEURAL_SUBFRAME_SAMPLES],
        }
    }

    pub(crate) fn active_engine(&self) -> NoiseSuppressionEngine {
        match &self.neural {
            NeuralDenoiser::None => NoiseSuppressionEngine::WebRtcStandard,
            NeuralDenoiser::RnNoise(_) => NoiseSuppressionEngine::RnNoise,
            #[cfg(target_pointer_width = "64")]
            NeuralDenoiser::DeepFilter { .. } => NoiseSuppressionEngine::DeepFilterNet,
        }
    }

    /// Re-initializes the AEC3/NS/AGC2 state (e.g. after switching earpiece <-> speakerphone <-> BT).
    pub(crate) fn reset(&mut self) {
        let enable_webrtc_ns = matches!(self.neural, NeuralDenoiser::None);
        self.aec_apm = build_aec_apm(enable_webrtc_ns);
        self.agc_apm = build_agc_apm();
        self.resampler.reset();
        match &mut self.neural {
            NeuralDenoiser::None => {}
            NeuralDenoiser::RnNoise(state) => {
                *state = DenoiseState::new();
            }
            #[cfg(target_pointer_width = "64")]
            NeuralDenoiser::DeepFilter { worker, slow_streak } => {
                *slow_streak = 0;
                worker.reset();
            }
        }
    }

    /// Feeds the exact speaker playout PCM (far-end voice + local soundboard monitor)
    /// into AEC3's render reference in 10 ms (160-sample) subframes.
    pub(crate) fn feed_render(&mut self, pcm: &[i16], stream_delay_ms: i32) {
        let clamped_delay = stream_delay_ms.clamp(0, 500);
        let _ = self.aec_apm.set_stream_delay_ms(clamped_delay);

        for chunk in pcm.chunks_exact(VOIP_SUBFRAME_SAMPLES) {
            let _ = self.aec_apm.process_render_i16(chunk, &mut self.render_scratch);
        }
    }

    /// Processes raw microphone capture PCM in 10 ms (160-sample) subframes.
    /// When `is_muted` is true, skips DSP and returns silence so AGC2 never boosts mute noise.
    pub(crate) fn process_capture(&mut self, mic_pcm: &[i16], is_muted: bool) -> Vec<i16> {
        if is_muted {
            self.aec_apm.set_capture_output_used(false);
            self.agc_apm.set_capture_output_used(false);
            return vec![0i16; mic_pcm.len()];
        }

        self.aec_apm.set_capture_output_used(true);
        self.agc_apm.set_capture_output_used(true);
        let mut out = vec![0i16; mic_pcm.len()];

        let full_len = (mic_pcm.len() / VOIP_SUBFRAME_SAMPLES) * VOIP_SUBFRAME_SAMPLES;
        let neural_start = Instant::now();
        let mut ran_deep_filter = false;

        for (src, dst) in mic_pcm[..full_len]
            .chunks_exact(VOIP_SUBFRAME_SAMPLES)
            .zip(out[..full_len].chunks_exact_mut(VOIP_SUBFRAME_SAMPLES))
        {
            // Stage 1: High-pass filter + AEC3 (+ WebRTC NS when in WebRtcStandard mode)
            if self.aec_apm.process_capture_i16(src, &mut self.stage_scratch).is_err() {
                self.stage_scratch.copy_from_slice(src);
            }

            // Stage 2: Neural noise suppression (strictly before AGC2 so AGC never boosts room noise)
            match &mut self.neural {
                NeuralDenoiser::None => {}
                NeuralDenoiser::RnNoise(state) => {
                    // nnnoiseless expects f32 samples in the i16 range [-32768.0, 32767.0] at 48 kHz.
                    self.resampler
                        .upsample_10ms(&self.stage_scratch, 1.0, &mut self.neural_in);
                    let _vad = state.process_frame(&mut self.neural_out, &self.neural_in);
                    self.resampler
                        .downsample_10ms(&self.neural_out, 1.0, &mut self.stage_scratch);
                }
                #[cfg(target_pointer_width = "64")]
                NeuralDenoiser::DeepFilter { worker, .. } => {
                    ran_deep_filter = true;
                    // DeepFilterNet3 expects normalized f32 samples in [-1.0, 1.0] at 48 kHz.
                    self.resampler.upsample_10ms(
                        &self.stage_scratch,
                        1.0 / 32768.0,
                        &mut self.neural_in,
                    );
                    if let Some(enhanced) = worker.process_frame(self.neural_in) {
                        self.resampler
                            .downsample_10ms(&enhanced, 32768.0, &mut self.stage_scratch);
                    }
                }
            }

            // Stage 3: Adaptive Digital AGC2 on already-denoised speech
            if self.agc_apm.process_capture_i16(&self.stage_scratch, dst).is_err() {
                dst.copy_from_slice(&self.stage_scratch);
            }
        }

        if full_len < mic_pcm.len() {
            out[full_len..].copy_from_slice(&mic_pcm[full_len..]);
        }

        #[cfg(target_pointer_width = "64")]
        if ran_deep_filter {
            let elapsed_ms = neural_start.elapsed().as_millis();
            let should_fallback = match &mut self.neural {
                NeuralDenoiser::DeepFilter { slow_streak, .. } => {
                    if elapsed_ms > DEEPFILTER_BUDGET_MS_PER_60MS {
                        *slow_streak = slow_streak.saturating_add(1);
                        *slow_streak >= DEEPFILTER_MAX_SLOW_STREAK
                    } else {
                        *slow_streak = 0;
                        false
                    }
                }
                _ => false,
            };
            if should_fallback {
                log::warn!(
                    "DeepFilterNet3 exceeded real-time budget ({elapsed_ms} ms/60ms); falling back to nnnoiseless"
                );
                self.neural = NeuralDenoiser::RnNoise(DenoiseState::new());
            }
        }
        #[cfg(not(target_pointer_width = "64"))]
        let _ = (neural_start, ran_deep_filter);

        out
    }
}

/// Mixes a Call Audio Emoji soundboard overlay into uplink PCM *after* WebRTC APM & neural NS.
/// Running this post-DSP guarantees that Noise Suppression never distorts sound effects
/// and AEC3 never cancels the emoji even while cancelling acoustic speaker bleed.
pub(crate) fn mix_soundboard_overlay(voice: &mut [i16], overlay: &[i16]) {
    let n = voice.len().min(overlay.len());
    for i in 0..n {
        let mixed =
            (voice[i] as f32) * SOUNDBOARD_VOICE_GAIN + (overlay[i] as f32) * SOUNDBOARD_EFFECT_GAIN;
        voice[i] = mixed.round().clamp(i16::MIN as f32, i16::MAX as f32) as i16;
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn rms(samples: &[i16]) -> f64 {
        if samples.is_empty() {
            return 0.0;
        }
        let sum_sq: f64 = samples.iter().map(|&s| (s as f64) * (s as f64)).sum();
        (sum_sq / samples.len() as f64).sqrt()
    }

    fn synth_speech_like_signal(len: usize, offset: usize) -> Vec<i16> {
        let mut out = Vec::with_capacity(len);
        for i in 0..len {
            let t = (offset + i) as f64 / VOIP_SAMPLE_RATE_HZ as f64;
            let env = 0.6 + 0.4 * (2.0 * std::f64::consts::PI * 3.5 * t).sin();
            let s = (2.0 * std::f64::consts::PI * 310.0 * t).sin() * 0.45
                + (2.0 * std::f64::consts::PI * 740.0 * t).sin() * 0.30
                + (2.0 * std::f64::consts::PI * 1450.0 * t).sin() * 0.25;
            out.push((s * env * 12_000.0).clamp(i16::MIN as f64, i16::MAX as f64) as i16);
        }
        out
    }

    fn synth_white_noise(len: usize, seed: &mut u64) -> Vec<i16> {
        let mut out = Vec::with_capacity(len);
        for _ in 0..len {
            *seed = seed
                .wrapping_mul(6364136223846793005)
                .wrapping_add(1442695040888963407);
            let sample = ((*seed >> 33) as i32 - (1 << 30)) as f64 / (1u64 << 30) as f64;
            out.push((sample * 2_500.0).clamp(i16::MIN as f64, i16::MAX as f64) as i16);
        }
        out
    }

    #[test]
    fn resampler_preserves_dc_and_voice_band_sine() {
        let mut r = Resampler16To48::new();
        let mut buf48 = [0.0f32; NEURAL_SUBFRAME_SAMPLES];
        let mut out16 = [0i16; VOIP_SUBFRAME_SAMPLES];

        // Steady DC should converge to exact unity gain after filter warmup.
        let dc = [10_000i16; VOIP_SUBFRAME_SAMPLES];
        r.upsample_10ms(&dc, 1.0, &mut buf48);
        r.downsample_10ms(&buf48, 1.0, &mut out16);
        r.upsample_10ms(&dc, 1.0, &mut buf48);
        r.downsample_10ms(&buf48, 1.0, &mut out16);
        for &s in &out16[16..] {
            assert!((s - 10_000).abs() <= 2, "expected ~10000 DC, got {s}");
        }

        // 1 kHz voice-band sine round-trip preserves amplitude closely.
        r.reset();
        let mut last_in_rms = 0.0;
        let mut last_out_rms = 0.0;
        for f in 0..4 {
            let mut sine = [0i16; VOIP_SUBFRAME_SAMPLES];
            for i in 0..VOIP_SUBFRAME_SAMPLES {
                let t = (f * VOIP_SUBFRAME_SAMPLES + i) as f64 / VOIP_SAMPLE_RATE_HZ as f64;
                sine[i] = ((2.0 * std::f64::consts::PI * 1000.0 * t).sin() * 12_000.0) as i16;
            }
            r.upsample_10ms(&sine, 1.0 / 32768.0, &mut buf48);
            r.downsample_10ms(&buf48, 32768.0, &mut out16);
            last_in_rms = rms(&sine);
            last_out_rms = rms(&out16);
        }
        assert!(
            (last_out_rms - last_in_rms).abs() < last_in_rms * 0.05,
            "1 kHz sine RMS drifted too far: in={last_in_rms:.1}, out={last_out_rms:.1}"
        );
    }

    #[test]
    fn processes_60ms_capture_and_20ms_render_without_length_mismatch() {
        let mut proc = VoipAudioProcessor::new();
        let render_20ms = synth_speech_like_signal(320, 0);
        let capture_60ms = synth_speech_like_signal(960, 0);

        proc.feed_render(&render_20ms, 80);
        let out = proc.process_capture(&capture_60ms, false);
        assert_eq!(out.len(), 960);
    }

    #[test]
    fn rnnoise_engine_suppresses_stationary_white_noise_and_keeps_emoji_intact() {
        // 1. Verify nnnoiseless + 3:1 resampler directly attenuates stationary white noise
        //    (without AGC2's initial +8 dB digital headroom boost masking the attenuation).
        let mut resampler = Resampler16To48::new();
        let mut denoise = DenoiseState::new();
        let mut buf48_in = [0.0f32; NEURAL_SUBFRAME_SAMPLES];
        let mut buf48_out = [0.0f32; NEURAL_SUBFRAME_SAMPLES];
        let mut out16 = [0i16; VOIP_SUBFRAME_SAMPLES];
        let mut last_in_rms = 0.0;
        let mut last_out_rms = 0.0;

        let mut seed = 42u64;
        for _ in 0..40 {
            let noise = synth_white_noise(VOIP_SUBFRAME_SAMPLES, &mut seed);
            resampler.upsample_10ms(&noise, 1.0, &mut buf48_in);
            let _vad = denoise.process_frame(&mut buf48_out, &buf48_in);
            resampler.downsample_10ms(&buf48_out, 1.0, &mut out16);
            last_in_rms = rms(&noise);
            last_out_rms = rms(&out16);
        }
        assert!(
            last_out_rms < last_in_rms * 0.80,
            "expected nnnoiseless to attenuate white noise (in={last_in_rms:.1}, out={last_out_rms:.1})"
        );

        // 2. Verify full VoipAudioProcessor with RnNoise runs 60 ms frames cleanly
        //    and preserves post-DSP Audio Emoji overlay at full strength even when muted.
        let mut proc = VoipAudioProcessor::with_engine(NoiseSuppressionEngine::RnNoise, None);
        assert_eq!(proc.active_engine(), NoiseSuppressionEngine::RnNoise);
        let speech = synth_speech_like_signal(960, 0);
        let processed = proc.process_capture(&speech, false);
        assert_eq!(processed.len(), 960);

        let mut muted_out = proc.process_capture(&speech, true);
        mix_soundboard_overlay(&mut muted_out, &speech);
        let expected_rms = rms(&speech) * (SOUNDBOARD_EFFECT_GAIN as f64);
        assert!((rms(&muted_out) - expected_rms).abs() < 25.0);
    }

    #[test]
    fn missing_deepfilter_model_falls_back_cleanly_to_rnnoise() {
        let proc = VoipAudioProcessor::with_engine(
            NoiseSuppressionEngine::DeepFilterNet,
            Some("/nonexistent/DeepFilterNet3_onnx.tar.gz"),
        );
        assert_eq!(proc.active_engine(), NoiseSuppressionEngine::RnNoise);
    }

    #[cfg(target_pointer_width = "64")]
    #[test]
    fn deepfilter_loads_and_processes_real_tarball_when_env_provided() {
        let Ok(model_path) = std::env::var("WUPP_TEST_DF3_MODEL") else {
            return;
        };
        let _probe = DeepFilterWorker::spawn(&model_path).expect("DeepFilterWorker::spawn failed");
        drop(_probe);

        let mut proc = VoipAudioProcessor::with_engine(
            NoiseSuppressionEngine::DeepFilterNet,
            Some(&model_path),
        );
        assert_eq!(proc.active_engine(), NoiseSuppressionEngine::DeepFilterNet);

        let speech = synth_speech_like_signal(960, 0);
        let out = proc.process_capture(&speech, false);
        assert_eq!(out.len(), 960);
        proc.reset();
        let out2 = proc.process_capture(&speech, false);
        assert_eq!(out2.len(), 960);
    }

    #[test]
    fn muted_capture_stays_silent_and_post_apm_emoji_overlay_is_preserved() {
        let mut proc = VoipAudioProcessor::new();
        let mic = synth_speech_like_signal(960, 0);
        let emoji = synth_speech_like_signal(960, 100);

        proc.feed_render(&emoji, 60);
        let mut cleaned = proc.process_capture(&mic, true);
        assert!(
            cleaned.iter().all(|&s| s == 0),
            "muted capture must be strictly zero before overlay"
        );

        mix_soundboard_overlay(&mut cleaned, &emoji);
        let expected_rms = rms(&emoji) * (SOUNDBOARD_EFFECT_GAIN as f64);
        let actual_rms = rms(&cleaned);
        assert!(
            (actual_rms - expected_rms).abs() < 25.0,
            "emoji overlay RMS {actual_rms:.1} should match expected {expected_rms:.1}"
        );
    }

    #[test]
    fn aec3_attenuates_acoustic_echo_from_render_reference() {
        let mut proc = VoipAudioProcessor::new();
        let frame_len = 960;
        let mut last_in_rms = 0.0;
        let mut last_out_rms = 0.0;

        for frame_idx in 0..25 {
            let far = synth_speech_like_signal(frame_len, frame_idx * frame_len);
            proc.feed_render(&far, 0);

            let echo: Vec<i16> = far.iter().map(|&s| (s as f32 * 0.5) as i16).collect();
            let cleaned = proc.process_capture(&echo, false);

            last_in_rms = rms(&echo);
            last_out_rms = rms(&cleaned);
        }

        assert!(
            last_out_rms < last_in_rms * 0.35,
            "expected AEC3 to strongly attenuate echo (in RMS={last_in_rms:.1}, out RMS={last_out_rms:.1})"
        );
    }

    #[test]
    fn reset_reinitializes_cleanly() {
        let mut proc = VoipAudioProcessor::with_engine(NoiseSuppressionEngine::RnNoise, None);
        let sig = synth_speech_like_signal(960, 0);
        proc.feed_render(&sig, 80);
        let _ = proc.process_capture(&sig, false);
        proc.reset();
        let out = proc.process_capture(&sig, false);
        assert_eq!(out.len(), 960);
    }
}
