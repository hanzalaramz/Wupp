use sonora::config::{
    AdaptiveDigital, EchoCanceller, FixedDigital, GainController2, HighPassFilter,
    NoiseSuppression, NoiseSuppressionLevel, TransparentModeType,
};
use sonora::{AudioProcessing, Config, StreamConfig};

pub(crate) const VOIP_SAMPLE_RATE_HZ: u32 = 16_000;
pub(crate) const VOIP_SUBFRAME_SAMPLES: usize = 160; // 10 ms at 16 kHz mono

// Matches CallSoundboardInjector gains in Kotlin so post-APM emoji mixing
// preserves the exact loudness balance between voice and soundboard effects.
const SOUNDBOARD_VOICE_GAIN: f32 = 0.78;
const SOUNDBOARD_EFFECT_GAIN: f32 = 0.88;

fn build_apm() -> AudioProcessing {
    let config = Config {
        high_pass_filter: Some(HighPassFilter::default()),
        echo_canceller: Some(EchoCanceller {
            enforce_high_pass_filtering: true,
            transparent_mode: TransparentModeType::Hmm,
        }),
        noise_suppression: Some(NoiseSuppression {
            level: NoiseSuppressionLevel::Moderate,
            analyze_linear_aec_output_when_available: true,
        }),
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

/// Pure-Rust WebRTC Audio Processing Module (HPF + AEC3 + NS + AGC2) for a single VoIP call.
pub(crate) struct VoipAudioProcessor {
    apm: AudioProcessing,
    render_scratch: [i16; VOIP_SUBFRAME_SAMPLES],
}

impl VoipAudioProcessor {
    pub(crate) fn new() -> Self {
        Self {
            apm: build_apm(),
            render_scratch: [0i16; VOIP_SUBFRAME_SAMPLES],
        }
    }

    /// Re-initializes the AEC3/NS/AGC2 state (e.g. after switching earpiece <-> speakerphone <-> BT).
    pub(crate) fn reset(&mut self) {
        self.apm = build_apm();
    }

    /// Feeds the exact speaker playout PCM (far-end voice + local soundboard monitor)
    /// into AEC3's render reference in 10 ms (160-sample) subframes.
    pub(crate) fn feed_render(&mut self, pcm: &[i16], stream_delay_ms: i32) {
        let clamped_delay = stream_delay_ms.clamp(0, 500);
        let _ = self.apm.set_stream_delay_ms(clamped_delay);

        for chunk in pcm.chunks_exact(VOIP_SUBFRAME_SAMPLES) {
            let _ = self.apm.process_render_i16(chunk, &mut self.render_scratch);
        }
    }

    /// Processes raw microphone capture PCM in 10 ms (160-sample) subframes.
    /// When `is_muted` is true, skips DSP and returns silence so AGC2 never boosts mute noise.
    pub(crate) fn process_capture(&mut self, mic_pcm: &[i16], is_muted: bool) -> Vec<i16> {
        if is_muted {
            self.apm.set_capture_output_used(false);
            return vec![0i16; mic_pcm.len()];
        }

        self.apm.set_capture_output_used(true);
        let mut out = vec![0i16; mic_pcm.len()];

        let full_len = (mic_pcm.len() / VOIP_SUBFRAME_SAMPLES) * VOIP_SUBFRAME_SAMPLES;
        for (src, dst) in mic_pcm[..full_len]
            .chunks_exact(VOIP_SUBFRAME_SAMPLES)
            .zip(out[..full_len].chunks_exact_mut(VOIP_SUBFRAME_SAMPLES))
        {
            if self.apm.process_capture_i16(src, dst).is_err() {
                dst.copy_from_slice(src);
            }
        }
        if full_len < mic_pcm.len() {
            out[full_len..].copy_from_slice(&mic_pcm[full_len..]);
        }

        out
    }
}

/// Mixes a Call Audio Emoji soundboard overlay into uplink PCM *after* WebRTC APM.
/// Running this post-APM guarantees that Noise Suppression never distorts sound effects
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
        // Multi-harmonic signal modulated by a speech-like envelope so AEC3 can lock onto it.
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
    fn muted_capture_stays_silent_and_post_apm_emoji_overlay_is_preserved() {
        let mut proc = VoipAudioProcessor::new();
        let mic = synth_speech_like_signal(960, 0);
        let emoji = synth_speech_like_signal(960, 100);

        // Even if the same emoji was played on the speaker render ref,
        // mixing the overlay *after* APM keeps the uplink emoji intact.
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
        let frame_len = 960; // 60 ms
        let mut last_in_rms = 0.0;
        let mut last_out_rms = 0.0;

        // Run ~1.5 seconds (25 x 60 ms) of far-end playback leaking back into the mic
        // with zero near-end speech so AEC3 adapts and cancels the echo.
        for frame_idx in 0..25 {
            let far = synth_speech_like_signal(frame_len, frame_idx * frame_len);
            proc.feed_render(&far, 0);

            // Simulate speaker-to-mic acoustic echo at 50% amplitude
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
        let mut proc = VoipAudioProcessor::new();
        let sig = synth_speech_like_signal(960, 0);
        proc.feed_render(&sig, 80);
        let _ = proc.process_capture(&sig, false);
        proc.reset();
        let out = proc.process_capture(&sig, false);
        assert_eq!(out.len(), 960);
    }
}
