//! How fast our camera's video is sent during a call, following what the other side reports.
//!
//! Adapted from ZapFast's `video_rate.rs` (MIT License, Copyright (c) 2026 Carmine Paolino,
//! https://github.com/crmne/zapfast). Wupp keeps one picture size per call, so only the rate part
//! is used here: no switching between picture sizes.
//!
//! The old controller started at the encoder's top rate and only guessed at trouble from keyframe
//! requests and our own audio loss. This one reads what the peer actually reports about our video
//! (RTCP): the share it lost, the round trip, its own bandwidth estimate (REMB) and how much it
//! really receives. It starts lower, cuts quickly when the path is in trouble, and climbs slowly
//! while it stays clean.
//!
//! The rate is what goes on the wire. In a 1:1 call the engine adds forward error correction (FEC)
//! next to the video, about one repair packet per eight video packets, so the encoder is given the
//! rate minus FEC's measured share.
//!
//! [`RateControl`] is plain state driven by the peer's reports, so it is tested without a call.
//! [`RateShare`] is what it publishes: the app's encoder loop reads it, the push path feeds it.

use std::collections::VecDeque;
use std::sync::atomic::{AtomicU32, AtomicU64, Ordering};
use std::time::{Duration, Instant};

/// The lowest rate a picture is sent at.
pub const MIN_BITRATE: u32 = 200_000;
/// Where a call starts: a clean picture at Wupp's call size, below what the path is assumed to
/// carry until the peer's reports say more.
pub const START_BITRATE: u32 = 700_000;
/// The encoder's top rate until the app says what its encoder was opened with.
pub const DEFAULT_ENCODER_MAX: u32 = 1_000_000;

/// After a sign of congestion, how long before the rate may rise again.
const CONGESTION_HOLD: Duration = Duration::from_secs(3);
/// The rise for a clean report, and how often it may be applied.
const RISE: f64 = 1.08;
const RISE_EVERY: Duration = Duration::from_secs(1);
/// Where a rate that met loss is remembered as the path's limit: a little under it.
const LOSS_CEILING: f64 = 0.9;
/// The rise past that limit: a slow probe, since the path lost video there not long ago.
const PROBE_RISE: f64 = 1.02;
/// Reported loss above this is congestion; below `LOSS_CLEAN` the path is clean. In between the
/// rate is not cut (a few percent is normal on Wi-Fi) but it holds off rising.
const LOSS_CONGESTED: f64 = 0.10;
const LOSS_CLEAN: f64 = 0.02;
/// What one round of dropped video costs the rate.
const DROP_CUT: f64 = 0.7;
/// How long a receiver estimate keeps capping the rate after the last one arrived.
const REMB_TTL: Duration = Duration::from_secs(10);
/// The bytes the peer must have received before what it says it receives is read: its rate starts
/// from nothing when the video does.
const RECEIVING_AFTER_BYTES: u32 = 500_000;
/// The share of what we sent that the peer must receive for the path to count as carrying it.
const RECEIVING_SHORT: f64 = 0.75;
/// How far back what we sent is measured, and the least of it before anything is compared.
const SENT_SPAN: Duration = Duration::from_secs(3);
const SENT_SPAN_MIN: Duration = Duration::from_secs(1);
/// A path falling short is sent a little under what the peer receives, so its queue drains.
const RECEIVING_CAP: f64 = 0.9;
/// Our own audio streams the reports can name.
const AUDIO_SSRC_MEMORY: usize = 4;
/// Round trip above the call's shortest that means a queue is filling on the path.
const QUEUE_DELAY: Duration = Duration::from_millis(250);
/// Round trip above the shortest at which the rate stops rising, short of cutting it.
const RISE_DELAY: Duration = Duration::from_millis(100);
/// What one queue-delay reading costs the rate, and how often it may.
const DELAY_CUT: f64 = 0.85;
const DELAY_CUT_EVERY: Duration = Duration::from_secs(1);
/// The least share of the rate the encoder is given: the engine sends at most one FEC packet per
/// two video packets, a third of what goes out.
const MIN_VIDEO_SHARE: f64 = 2.0 / 3.0;
/// The share the encoder gets before anything was measured: one FEC packet per eight video ones.
const DEFAULT_VIDEO_SHARE: f64 = 8.0 / 9.0;
/// The encoded video a measurement of FEC's share waits for, so one frame does not swing it.
const FEC_MEASURE_BYTES: u64 = 32 * 1024;
/// Seconds between the NTP era (1900) and the Unix one.
const NTP_UNIX_OFFSET: u64 = 2_208_988_800;
/// RTCP payload-specific feedback (PLI, FIR, REMB).
const RTCP_PAYLOAD_FEEDBACK: u8 = 206;

/// What the controller publishes, and what the push path and the app feed back.
#[derive(Debug)]
pub struct RateShare {
    /// The rate on the wire, video and FEC together.
    bitrate: AtomicU32,
    /// The encoder's top rate, as the app opened it.
    encoder_max: AtomicU32,
    /// The encoder's share of the rate, in millionths.
    video_share: AtomicU32,
    queue_drops: AtomicU32,
    sent_bytes: AtomicU64,
}

impl Default for RateShare {
    fn default() -> Self {
        Self {
            bitrate: AtomicU32::new(START_BITRATE),
            encoder_max: AtomicU32::new(DEFAULT_ENCODER_MAX),
            video_share: AtomicU32::new(millionths(DEFAULT_VIDEO_SHARE)),
            queue_drops: AtomicU32::new(0),
            sent_bytes: AtomicU64::new(0),
        }
    }
}

impl RateShare {
    /// The rate on the wire right now.
    pub fn bitrate(&self) -> u32 {
        self.bitrate.load(Ordering::Relaxed)
    }

    /// The app's encoder was opened with this top rate. Kept between [`MIN_BITRATE`] and 4 Mbit/s.
    pub fn set_encoder_max(&self, bps: u32) {
        self.encoder_max
            .store(bps.clamp(MIN_BITRATE, 4_000_000), Ordering::Relaxed);
    }

    pub fn encoder_max(&self) -> u32 {
        self.encoder_max.load(Ordering::Relaxed)
    }

    /// The push path found the queue to the engine full and dropped a frame.
    pub fn note_queue_drop(&self) {
        self.queue_drops.fetch_add(1, Ordering::Relaxed);
    }

    /// The frames dropped that way since the last time this was asked.
    pub fn take_queue_drops(&self) -> u32 {
        self.queue_drops.swap(0, Ordering::Relaxed)
    }

    /// The push path handed an access unit of `bytes` to the engine.
    pub fn note_sent(&self, bytes: usize) {
        let bytes = u64::try_from(bytes).unwrap_or(u64::MAX);
        self.sent_bytes.fetch_add(bytes, Ordering::Relaxed);
    }

    pub fn sent_bytes(&self) -> u64 {
        self.sent_bytes.load(Ordering::Relaxed)
    }

    /// The share of the rate the encoder gets, the rest left to FEC.
    pub fn video_share(&self) -> f64 {
        f64::from(self.video_share.load(Ordering::Relaxed)) / 1e6
    }

    /// The bitrate the encoder should run at: the rate minus FEC's share, never past its top.
    pub fn encoder_bitrate(&self) -> u32 {
        scale(self.bitrate(), self.video_share()).clamp(MIN_BITRATE.min(self.encoder_max()), self.encoder_max())
    }

    /// The highest rate on the wire: the encoder's top plus FEC's share on top of it.
    fn wire_ceiling(&self) -> u32 {
        scale(self.encoder_max(), 1.0 / self.video_share().max(MIN_VIDEO_SHARE))
    }
}

fn millionths(share: f64) -> u32 {
    (share.clamp(0.0, 1.0) * 1e6).round() as u32
}

/// Measures FEC's share of the video on the wire, from the call's running totals.
#[derive(Debug, Default)]
struct FecBudget {
    video: u64,
    fec: u64,
}

impl FecBudget {
    /// The encoder's share of the wire since the last measurement. `None` until enough video went
    /// out to tell.
    fn observe(&mut self, video_total: u64, fec_total: u64) -> Option<f64> {
        let video = video_total.saturating_sub(self.video);
        let fec = fec_total.saturating_sub(self.fec);
        if video < FEC_MEASURE_BYTES {
            return None;
        }
        self.video = video_total;
        self.fec = fec_total;
        let share = video as f64 / (video as f64 + fec as f64);
        Some(share.clamp(MIN_VIDEO_SHARE, 1.0))
    }
}

/// Why the rate moved, for the log.
#[allow(dead_code)] // The values are read through `Debug`, for the log.
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Reason {
    Loss(f64),
    Clean,
    SendDrops,
    CaptureDrops,
    Estimate(u32),
    Receiving(u32),
    Delay(Duration),
}

/// A move of the rate.
#[derive(Clone, Copy, Debug, PartialEq)]
pub struct Change {
    pub from: u32,
    pub to: u32,
    pub reason: Reason,
}

/// The adaptation, driven by the peer's RTCP and the send queue. Owned by the call's event loop.
#[derive(Debug)]
pub struct RateControl {
    bitrate: u32,
    congested_at: Option<Instant>,
    raised_at: Option<Instant>,
    /// A little under the rate the peer last reported loss at: clean reports climb quickly up to
    /// it and slowly past it.
    loss_ceiling: Option<u32>,
    /// The peer's latest estimate of what it can receive, and when it said so.
    estimate: Option<(u32, Instant)>,
    /// The shortest round trip of the call, and the latest one.
    round_trip_floor: Option<Duration>,
    round_trip: Option<Duration>,
    delay_cut_at: Option<Instant>,
    /// Bytes handed to the engine at each of the peer's recent reports.
    sent: VecDeque<(Instant, u64)>,
    /// Our own audio SSRCs, learnt from reports that cover audio alone.
    audio_ssrcs: Vec<u32>,
    fec: FecBudget,
    share: std::sync::Arc<RateShare>,
}

impl RateControl {
    pub fn new(share: std::sync::Arc<RateShare>) -> Self {
        let mut control = Self {
            bitrate: START_BITRATE,
            congested_at: None,
            raised_at: None,
            loss_ceiling: None,
            estimate: None,
            round_trip_floor: None,
            round_trip: None,
            delay_cut_at: None,
            sent: VecDeque::new(),
            audio_ssrcs: Vec::new(),
            fec: FecBudget::default(),
            share,
        };
        control.clamp(Instant::now());
        control.share.bitrate.store(control.bitrate, Ordering::Relaxed);
        control
    }

    pub fn bitrate(&self) -> u32 {
        self.bitrate
    }

    /// The latest round trip and the call's shortest, for the log.
    pub fn round_trips(&self) -> (Option<Duration>, Option<Duration>) {
        (self.round_trip, self.round_trip_floor)
    }

    /// The FEC bytes the engine has sent so far in the call, read against the video we handed it.
    pub fn on_fec_sent(&mut self, fec_total: u64) -> Option<f64> {
        let share = self.fec.observe(self.share.sent_bytes(), fec_total)?;
        self.share
            .video_share
            .store(millionths(share), Ordering::Relaxed);
        Some(share)
    }

    /// One RTCP packet from the peer: its report blocks as `(ssrc, fraction lost)`, whether it
    /// names our audio and our video stream, and any receiver estimates (REMB) it carried.
    pub fn on_rtcp(
        &mut self,
        reports_audio: bool,
        reports_video: bool,
        blocks: &[(u32, u8)],
        estimates: &[u32],
        now: Instant,
    ) -> Option<Change> {
        let mut change = None;
        for &estimate in estimates {
            change = self.on_estimate(estimate, now).or(change);
        }
        if reports_audio && !reports_video {
            for &(ssrc, _) in blocks {
                if !self.audio_ssrcs.contains(&ssrc) {
                    if self.audio_ssrcs.len() == AUDIO_SSRC_MEMORY {
                        self.audio_ssrcs.remove(0);
                    }
                    self.audio_ssrcs.push(ssrc);
                }
            }
            return change;
        }
        if !reports_video || blocks.is_empty() {
            return change;
        }
        // The blocks that can be about our video: all of them, less the ones known to be audio.
        // With nothing to tell them apart by, the worst of them.
        let video = blocks
            .iter()
            .filter(|(ssrc, _)| !self.audio_ssrcs.contains(ssrc))
            .map(|&(_, lost)| lost)
            .max();
        let Some(lost) = video.or_else(|| blocks.iter().map(|&(_, lost)| lost).max()) else {
            return change;
        };
        self.on_loss(lost, now).or(change)
    }

    /// The share of our video the peer lost since its last report, in RTCP's 1/256 units.
    pub fn on_loss(&mut self, fraction_lost: u8, now: Instant) -> Option<Change> {
        let loss = f64::from(fraction_lost) / 256.0;
        let before = self.bitrate;
        let reason = if loss > LOSS_CONGESTED {
            self.congested_at = Some(now);
            self.loss_ceiling = Some(scale(self.bitrate, LOSS_CEILING).max(MIN_BITRATE));
            self.bitrate = scale(self.bitrate, 1.0 - loss / 2.0);
            Reason::Loss(loss)
        } else if loss < LOSS_CLEAN && self.may_rise(now) {
            self.raised_at = Some(now);
            self.bitrate = self.risen(self.bitrate);
            Reason::Clean
        } else {
            if loss >= LOSS_CLEAN {
                self.congested_at = Some(now);
            }
            Reason::Loss(loss)
        };
        self.publish(now, before, reason)
    }

    /// The peer asked for a keyframe: it could not rebuild a picture, so the rate holds off
    /// rising for a while. Not cut: some phones ask once near the start of a clean call too.
    pub fn on_picture_lost(&mut self, now: Instant) {
        self.congested_at = Some(now);
    }

    /// A round trip measured from the peer's report on one of our sender reports. A path sent more
    /// than it carries queues before it loses anything, so a round trip well above the call's
    /// shortest cuts the rate, and one somewhat above it keeps the rate from rising.
    pub fn on_round_trip(&mut self, round_trip: Duration, now: Instant) -> Option<Change> {
        let floor = self
            .round_trip_floor
            .map_or(round_trip, |floor| floor.min(round_trip));
        self.round_trip_floor = Some(floor);
        self.round_trip = Some(round_trip);
        let queued = round_trip.saturating_sub(floor);
        if queued < RISE_DELAY {
            return None;
        }
        if queued < QUEUE_DELAY
            || self
                .delay_cut_at
                .is_some_and(|at| now.duration_since(at) < DELAY_CUT_EVERY)
        {
            self.congested_at = Some(now);
            return None;
        }
        let before = self.bitrate;
        self.delay_cut_at = Some(now);
        self.congested_at = Some(now);
        self.bitrate = scale(self.bitrate, DELAY_CUT);
        self.publish(now, before, Reason::Delay(queued))
    }

    /// The engine's send queue dropped video it could not take.
    pub fn on_send_drops(&mut self, now: Instant) -> Option<Change> {
        self.on_drops(now, Reason::SendDrops)
    }

    /// Frames from the camera could not all be handed to the engine.
    pub fn on_capture_drops(&mut self, now: Instant) -> Option<Change> {
        self.on_drops(now, Reason::CaptureDrops)
    }

    fn on_drops(&mut self, now: Instant, reason: Reason) -> Option<Change> {
        let before = self.bitrate;
        self.congested_at = Some(now);
        self.bitrate = scale(self.bitrate, DROP_CUT);
        self.publish(now, before, reason)
    }

    /// The peer's own estimate of what it can receive caps the rate while it is fresh.
    pub fn on_estimate(&mut self, bitrate: u32, now: Instant) -> Option<Change> {
        let before = self.bitrate;
        self.estimate = Some((bitrate, now));
        self.publish(now, before, Reason::Estimate(bitrate))
    }

    /// What the peer says it receives of our video caps the rate once it falls well short of what
    /// we actually sent: the path is queueing what it cannot carry. Ignored until the peer has had
    /// half a megabyte, and compared with what the encoder really made, never the target rate.
    pub fn on_peer_receiving(&mut self, receiving: PeerReceiving, now: Instant) -> Option<Change> {
        let sent = self.sent_rate(now)?;
        if receiving.bytes <= RECEIVING_AFTER_BYTES
            || receiving.bitrate == 0
            || f64::from(receiving.bitrate) >= sent * RECEIVING_SHORT
        {
            return None;
        }
        let before = self.bitrate;
        self.estimate = Some((scale(receiving.bitrate, RECEIVING_CAP), now));
        self.publish(now, before, Reason::Receiving(receiving.bitrate))
    }

    /// The encoded video's bitrate over the last few seconds, once a second of it is known.
    fn sent_rate(&mut self, now: Instant) -> Option<f64> {
        let total = self.share.sent_bytes();
        self.sent.push_back((now, total));
        while self
            .sent
            .get(1)
            .is_some_and(|&(at, _)| now.duration_since(at) >= SENT_SPAN)
        {
            self.sent.pop_front();
        }
        let &(since, before) = self.sent.front()?;
        let span = now.duration_since(since);
        (span >= SENT_SPAN_MIN)
            .then(|| total.saturating_sub(before) as f64 * 8.0 / span.as_secs_f64())
    }

    /// The rate after one clean report: up by [`RISE`] to the loss ceiling, by [`PROBE_RISE`]
    /// past it.
    fn risen(&self, bitrate: u32) -> u32 {
        match self.loss_ceiling {
            Some(ceiling) if bitrate >= ceiling => scale(bitrate, PROBE_RISE),
            Some(ceiling) => scale(bitrate, RISE).min(ceiling.max(scale(bitrate, PROBE_RISE))),
            None => scale(bitrate, RISE),
        }
    }

    fn may_rise(&self, now: Instant) -> bool {
        self.congested_at
            .is_none_or(|at| now.duration_since(at) >= CONGESTION_HOLD)
            && self
                .raised_at
                .is_none_or(|at| now.duration_since(at) >= RISE_EVERY)
    }

    /// Keeps the rate between the floor and what it may be right now: the encoder's top plus FEC,
    /// and the peer's estimate while that is fresh.
    fn clamp(&mut self, now: Instant) {
        let mut ceiling = self.share.wire_ceiling();
        if let Some((estimate, at)) = self.estimate
            && now.duration_since(at) < REMB_TTL
        {
            ceiling = ceiling.min(estimate);
        }
        self.bitrate = self.bitrate.clamp(MIN_BITRATE, ceiling.max(MIN_BITRATE));
    }

    /// Clamps the rate and publishes it when it moved.
    fn publish(&mut self, now: Instant, before: u32, reason: Reason) -> Option<Change> {
        self.clamp(now);
        if self.bitrate == before {
            return None;
        }
        self.share.bitrate.store(self.bitrate, Ordering::Relaxed);
        Some(Change {
            from: before,
            to: self.bitrate,
            reason,
        })
    }
}

/// One RTCP packet from the peer, read for what it says about our video: keyframe requests, the
/// round trip, loss, receiver estimates and how much the peer really receives.
pub fn on_rtcp_event(
    control: &mut RateControl,
    reports_audio: bool,
    reports_video: bool,
    report_blocks: &[whatsapp_rust::wacore::voip_control::MediaRtcpReportBlock],
    feedback: &[whatsapp_rust::wacore::voip_control::MediaRtcpFeedback],
    now: Instant,
) -> Option<Change> {
    let mut change = None;
    for item in feedback {
        // A PLI or a FIR: a picture the peer could not rebuild.
        if item.packet_type == RTCP_PAYLOAD_FEEDBACK && matches!(item.fmt, 1 | 4) {
            control.on_picture_lost(now);
        }
    }
    // Every block answering one of our sender reports measures the same path; the shortest is the
    // one least held up on the way.
    let ntp_now = ntp_middle(std::time::SystemTime::now());
    let rtt = report_blocks
        .iter()
        .filter_map(|block| {
            round_trip(
                block.last_sender_report,
                block.delay_since_last_sender_report,
                ntp_now,
            )
        })
        .min();
    if let Some(rtt) = rtt {
        change = control.on_round_trip(rtt, now).or(change);
    }
    let blocks: Vec<(u32, u8)> = report_blocks
        .iter()
        .map(|block| (block.ssrc, block.fraction_lost))
        .collect();
    let estimates: Vec<u32> = feedback
        .iter()
        .filter(|item| item.packet_type == RTCP_PAYLOAD_FEEDBACK && item.fmt == 15)
        .filter_map(|item| remb_bitrate(&item.fci))
        .collect();
    change = control
        .on_rtcp(reports_audio, reports_video, &blocks, &estimates, now)
        .or(change);
    // After the estimates, so a path falling short is capped at what it carries even when the
    // same packet's REMB says more.
    if reports_video
        && !reports_audio
        && let Some(block) = report_blocks.first()
        && let Some(receiving) = peer_receiving(&block.profile_extension)
    {
        change = control.on_peer_receiving(receiving, now).or(change);
    }
    change
}

fn scale(bitrate: u32, factor: f64) -> u32 {
    (f64::from(bitrate) * factor)
        .round()
        .clamp(0.0, f64::from(u32::MAX)) as u32
}

/// The middle 32 bits of the NTP timestamp for `now`, the form RTCP's LSR field takes.
pub fn ntp_middle(now: std::time::SystemTime) -> u32 {
    let since = now
        .duration_since(std::time::UNIX_EPOCH)
        .unwrap_or_default();
    let seconds = since.as_secs().wrapping_add(NTP_UNIX_OFFSET);
    let fraction = (u64::from(since.subsec_nanos()) << 32) / 1_000_000_000;
    (((seconds & 0xffff) << 16) | (fraction >> 16)) as u32
}

/// The round trip a report block measures (RFC 3550, 6.4.1): from when our sender report left
/// (LSR) to `now`, minus the time the peer held it (DLSR). All in units of 1/65536 s. `None`
/// before the peer has had a sender report, or when the clocks disagree.
pub fn round_trip(last_sender_report: u32, delay_since: u32, now: u32) -> Option<Duration> {
    if last_sender_report == 0 {
        return None;
    }
    let units = now
        .wrapping_sub(last_sender_report)
        .wrapping_sub(delay_since);
    if units >= 0x8000_0000 {
        return None;
    }
    Some(Duration::from_micros(u64::from(units) * 1_000_000 / 65_536))
}

/// A receiver estimate (RTCP PSFB "REMB") from one feedback item's FCI, in bits per second.
pub fn remb_bitrate(fci: &[u8]) -> Option<u32> {
    if fci.get(..4)? != b"REMB" {
        return None;
    }
    let exponent = u32::from(*fci.get(5)? >> 2);
    let mantissa =
        (u64::from(fci[5] & 0x03) << 16) | (u64::from(*fci.get(6)?) << 8) | u64::from(*fci.get(7)?);
    Some(u32::try_from(mantissa << exponent.min(40)).unwrap_or(u32::MAX))
}

/// What the peer says it has received of our video, from the 24-byte WhatsApp extension on its
/// report block for our video stream.
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub struct PeerReceiving {
    /// All the bytes received since the video started (word 0).
    pub bytes: u32,
    /// The rate it receives at now, in bits per second (word 5).
    pub bitrate: u32,
}

/// Reads [`PeerReceiving`] from a report block's extension: big-endian 32-bit words, of which the
/// first and the sixth are understood. `None` for one shorter than 24 bytes.
pub fn peer_receiving(extension: &[u8]) -> Option<PeerReceiving> {
    let word = |at: usize| {
        let bytes = extension.get(at * 4..at * 4 + 4)?;
        Some(u32::from_be_bytes(bytes.try_into().ok()?))
    };
    Some(PeerReceiving {
        bytes: word(0)?,
        bitrate: word(5)?,
    })
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::Arc;

    fn control() -> (RateControl, Arc<RateShare>) {
        let share = Arc::new(RateShare::default());
        (RateControl::new(Arc::clone(&share)), share)
    }

    #[test]
    fn starts_at_the_start_rate_and_gives_the_encoder_its_share() {
        let (control, share) = control();
        assert_eq!(control.bitrate(), START_BITRATE);
        assert_eq!(share.bitrate(), START_BITRATE);
        // 700 kbit/s on the wire, 8/9 of it for the encoder.
        assert_eq!(share.encoder_bitrate(), 622_222);
    }

    #[test]
    fn clean_reports_climb_once_a_second_up_to_the_encoder_top() {
        let (mut control, share) = control();
        let start = Instant::now();
        assert!(control.on_loss(0, start).is_some());
        // A second clean report in the same second does not climb again.
        assert!(control.on_loss(0, start + Duration::from_millis(500)).is_none());
        for second in 1..40 {
            control.on_loss(0, start + Duration::from_secs(second));
        }
        // The encoder never goes past what it was opened with.
        assert_eq!(share.encoder_bitrate(), DEFAULT_ENCODER_MAX);
    }

    #[test]
    fn heavy_loss_cuts_and_holds_off_rising() {
        let (mut control, _) = control();
        let start = Instant::now();
        // 25% lost: cut by half of that.
        let change = control.on_loss(64, start).expect("a cut");
        assert_eq!(change.to, 612_500);
        // Clean right after: held for a few seconds.
        assert!(control.on_loss(0, start + Duration::from_secs(1)).is_none());
        assert!(control.on_loss(0, start + Duration::from_secs(4)).is_some());
    }

    #[test]
    fn small_loss_neither_cuts_nor_climbs() {
        let (mut control, _) = control();
        let now = Instant::now();
        // About 4%: a normal wireless link.
        assert!(control.on_loss(10, now).is_none());
        assert_eq!(control.bitrate(), START_BITRATE);
    }

    #[test]
    fn drops_cut_hard_but_never_below_the_floor() {
        let (mut control, _) = control();
        let now = Instant::now();
        for _ in 0..10 {
            control.on_send_drops(now);
        }
        assert_eq!(control.bitrate(), MIN_BITRATE);
    }

    #[test]
    fn a_fresh_estimate_caps_the_rate_and_an_old_one_does_not() {
        let (mut control, _) = control();
        let now = Instant::now();
        control.on_estimate(400_000, now);
        assert_eq!(control.bitrate(), 400_000);
        // Long after, clean reports may climb past it again.
        let later = now + REMB_TTL + Duration::from_secs(1);
        control.on_loss(0, later);
        assert!(control.bitrate() > 400_000);
    }

    #[test]
    fn a_growing_round_trip_cuts_the_rate() {
        let (mut control, _) = control();
        let now = Instant::now();
        assert!(control.on_round_trip(Duration::from_millis(80), now).is_none());
        assert!(control
            .on_round_trip(Duration::from_millis(200), now + Duration::from_secs(1))
            .is_none());
        let change = control
            .on_round_trip(Duration::from_millis(400), now + Duration::from_secs(2))
            .expect("a cut");
        assert_eq!(change.to, 595_000);
    }

    #[test]
    fn audio_reports_are_told_apart_from_video_ones() {
        let (mut control, _) = control();
        let now = Instant::now();
        // An audio-only report teaches the audio SSRC.
        control.on_rtcp(true, false, &[(1, 200)], &[], now);
        assert_eq!(control.bitrate(), START_BITRATE);
        // A mixed report: the audio block's loss is ignored, the video block is clean.
        control.on_rtcp(true, true, &[(1, 200), (2, 0)], &[], now);
        assert!(control.bitrate() > START_BITRATE);
    }

    #[test]
    fn fec_share_is_measured_from_what_was_sent() {
        let (mut control, share) = control();
        share.note_sent(64 * 1024);
        assert_eq!(control.on_fec_sent(16 * 1024), Some(0.8));
        // Not enough new video since: the last share holds.
        share.note_sent(1024);
        assert_eq!(control.on_fec_sent(20 * 1024), None);
        assert!((share.video_share() - 0.8).abs() < 1e-6);
    }

    #[test]
    fn reads_remb_and_the_peer_extension() {
        // Exponent 3, mantissa 50_000: 400_000 bit/s.
        let mantissa: u32 = 50_000;
        let fci = [
            b'R',
            b'E',
            b'M',
            b'B',
            1,
            (3 << 2) | ((mantissa >> 16) as u8 & 0x03),
            (mantissa >> 8) as u8,
            mantissa as u8,
        ];
        assert_eq!(remb_bitrate(&fci), Some(400_000));
        assert_eq!(remb_bitrate(b"NOPE1234"), None);

        let mut extension = vec![0u8; 24];
        extension[..4].copy_from_slice(&600_000u32.to_be_bytes());
        extension[20..24].copy_from_slice(&350_000u32.to_be_bytes());
        assert_eq!(
            peer_receiving(&extension),
            Some(PeerReceiving {
                bytes: 600_000,
                bitrate: 350_000
            })
        );
        assert_eq!(peer_receiving(&extension[..20]), None);
    }

    #[test]
    fn round_trip_reads_lsr_and_dlsr() {
        // Sent at 1.0 s, held 0.5 s, back at 2.0 s: 0.5 s round trip.
        assert_eq!(
            round_trip(65_536, 32_768, 131_072),
            Some(Duration::from_millis(500))
        );
        assert_eq!(round_trip(0, 0, 131_072), None);
        // Came back before it left: clocks disagree.
        assert_eq!(round_trip(131_072, 0, 65_536), None);
    }
}
