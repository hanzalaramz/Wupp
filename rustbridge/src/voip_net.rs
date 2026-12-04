//! Keeps a call alive through short network drops: a Wi-Fi hiccup, a few seconds of no mobile
//! signal, or a switch between Wi-Fi and mobile data.
//!
//! The engine's relay transport ends the call as soon as its UDP socket reports an error, and
//! Android reports one the moment the current network goes away (`ENETUNREACH`,
//! `EADDRNOTAVAIL`, ...). This flow sits under the engine's DTLS/SCTP stack through the public
//! `Client::set_relay_datagram_dialer` hook and turns those errors into plain packet loss for a
//! grace window, so the call freezes and comes back instead of hanging up.
//!
//! It keeps the socket the call was set up on for as long as that socket's address still exists,
//! because the relay knows the call by that address. Only when the phone's address has really
//! changed (a new default network) does it open a second socket on the new network and send from
//! there; it keeps listening on both, and whichever one the relay answers on wins.
//!
//! Nothing here sends anything the engine didn't ask for: no extra pings, no extra relay requests.

use std::io;
use std::net::SocketAddr;
use std::sync::{Arc, Mutex};
use std::task::{Context, Poll};
use std::time::{Duration, Instant};

use async_trait::async_trait;
use tokio::io::ReadBuf;
use tokio::net::UdpSocket;
use whatsapp_rust::voip::transport::{BoxedDatagram, DatagramDialer, DialDatagram};
use whatsapp_rust::voip::{RelayResult, RelayTransportError};

/// How long send/receive errors are hidden from the engine before the call is allowed to end.
/// Close to how long WhatsApp itself keeps a call on "Reconnecting…".
pub const NETWORK_GRACE: Duration = Duration::from_secs(30);
/// No packet from the relay for this long means the path is down, even without a socket error
/// (for example Wi-Fi that is still joined but has stopped passing traffic). The relay answers our
/// keepalive every second, so a healthy call never goes this quiet.
const INBOUND_SILENCE: Duration = Duration::from_millis(2_500);
/// At most one new socket per this long while looking for a working network.
const PROBE_INTERVAL: Duration = Duration::from_secs(1);
/// Swallowed receive errors handled in one poll before yielding.
const MAX_RECV_ERRORS_PER_POLL: usize = 4;

/// Told when the call loses its network (`true`) and when packets flow again (`false`).
pub type NetworkStateCallback = Arc<dyn Fn(bool) + Send + Sync>;

/// Installed once per client; dials every relay socket of every call.
pub struct ResilientRelayDialer {
    on_state: NetworkStateCallback,
}

impl ResilientRelayDialer {
    pub fn new(on_state: NetworkStateCallback) -> Self {
        Self { on_state }
    }
}

#[async_trait]
impl DatagramDialer for ResilientRelayDialer {
    async fn dial(&self, relay: SocketAddr) -> RelayResult<BoxedDatagram> {
        // Same bind the engine's own dialer uses, so a working network behaves exactly as before.
        let socket = connect_udp(relay).await.map_err(RelayTransportError::adapter)?;
        let flow = ResilientRelayFlow::new(relay, socket, Arc::clone(&self.on_state))
            .map_err(RelayTransportError::adapter)?;
        Ok(Box::new(flow))
    }
}

fn bind_addr_for(relay: SocketAddr) -> &'static str {
    if relay.is_ipv6() { "[::]:0" } else { "0.0.0.0:0" }
}

async fn connect_udp(relay: SocketAddr) -> io::Result<UdpSocket> {
    let socket = UdpSocket::bind(bind_addr_for(relay)).await?;
    socket.connect(relay).await?;
    Ok(socket)
}

/// A socket on whatever network is the default right now. Plain syscalls, no waiting: a UDP
/// connect only picks a route, so with no network it fails at once.
fn connect_udp_now(relay: SocketAddr) -> io::Result<UdpSocket> {
    let std_socket = std::net::UdpSocket::bind(bind_addr_for(relay))?;
    std_socket.connect(relay)?;
    std_socket.set_nonblocking(true)?;
    UdpSocket::from_std(std_socket)
}

/// Errors that mean "the network went away or changed", as opposed to a bug or a closed socket.
pub fn is_network_error(err: &io::Error) -> bool {
    use io::ErrorKind::*;
    if matches!(
        err.kind(),
        ConnectionRefused
            | NetworkUnreachable
            | HostUnreachable
            | NetworkDown
            | AddrNotAvailable
            | PermissionDenied
            | ConnectionReset
    ) {
        return true;
    }
    // Linux/Android numbers for the ones std has no stable kind for.
    matches!(
        err.raw_os_error(),
        Some(
            1 // EPERM: Android firewall drops sends on a network that was just torn down
                | 64 // ENONET
                | 99 // EADDRNOTAVAIL
                | 100 // ENETDOWN
                | 101 // ENETUNREACH
                | 105 // ENOBUFS
                | 111 // ECONNREFUSED (ICMP port unreachable on a connected socket)
                | 112 // EHOSTDOWN
                | 113 // EHOSTUNREACH
        )
    )
}

struct FlowState {
    /// The socket the call was set up on. The relay knows the call by its address.
    primary: Arc<UdpSocket>,
    /// A socket on the new network, opened once the primary's address stopped existing.
    fallback: Option<Arc<UdpSocket>>,
    send_on_fallback: bool,
    /// When the current run of send/receive errors started.
    errors_since: Option<Instant>,
    last_inbound: Instant,
    seen_inbound: bool,
    last_probe: Option<Instant>,
    reconnecting: bool,
}

impl FlowState {
    fn send_socket(&self) -> Arc<UdpSocket> {
        match (&self.fallback, self.send_on_fallback) {
            (Some(fallback), true) => Arc::clone(fallback),
            _ => Arc::clone(&self.primary),
        }
    }
}

/// What a probe decided about which socket to send from.
#[derive(Debug, PartialEq, Eq)]
pub enum PathChoice {
    /// The default network still uses the address the call is on: keep waiting for it.
    Keep,
    /// The default network is the one the call was set up on again.
    BackToPrimary,
    /// The phone has a new address: send from a socket on it.
    MoveToNew,
}

/// Decides what to do after opening a socket on the current default network.
pub fn choose_path(
    primary_ip: std::net::IpAddr,
    sending_ip: std::net::IpAddr,
    probe_ip: std::net::IpAddr,
) -> PathChoice {
    if probe_ip.is_unspecified() || probe_ip == sending_ip {
        PathChoice::Keep
    } else if probe_ip == primary_ip {
        PathChoice::BackToPrimary
    } else {
        PathChoice::MoveToNew
    }
}

pub struct ResilientRelayFlow {
    relay: SocketAddr,
    /// What DTLS/SCTP were keyed on. Never sent anywhere, so it stays the same after a move.
    local: SocketAddr,
    state: Mutex<FlowState>,
    on_state: NetworkStateCallback,
}

impl ResilientRelayFlow {
    fn new(relay: SocketAddr, socket: UdpSocket, on_state: NetworkStateCallback) -> io::Result<Self> {
        let local = socket.local_addr()?;
        Ok(Self {
            relay,
            local,
            state: Mutex::new(FlowState {
                primary: Arc::new(socket),
                fallback: None,
                send_on_fallback: false,
                errors_since: None,
                last_inbound: Instant::now(),
                seen_inbound: false,
                last_probe: None,
                reconnecting: false,
            }),
            on_state,
        })
    }

    fn lock(&self) -> std::sync::MutexGuard<'_, FlowState> {
        self.state.lock().unwrap_or_else(|e| e.into_inner())
    }

    fn set_reconnecting(&self, st: &mut FlowState, reconnecting: bool) {
        if st.reconnecting != reconnecting {
            st.reconnecting = reconnecting;
            (self.on_state)(reconnecting);
        }
    }

    /// Notes a network error. Returns `true` while the grace window still covers it.
    fn absorb_error(&self, st: &mut FlowState, err: &io::Error, now: Instant) -> bool {
        let since = *st.errors_since.get_or_insert(now);
        if now.duration_since(since) >= NETWORK_GRACE {
            log::warn!("voip net: no network for {}s, letting the call end ({err})", NETWORK_GRACE.as_secs());
            return false;
        }
        self.set_reconnecting(st, true);
        self.probe_new_path(st, now);
        true
    }

    /// Opens a socket on the current default network and switches to it if the phone's address
    /// changed. Cheap and rate limited; with no network at all it fails at once and keeps waiting.
    fn probe_new_path(&self, st: &mut FlowState, now: Instant) {
        if st.last_probe.is_some_and(|t| now.duration_since(t) < PROBE_INTERVAL) {
            return;
        }
        st.last_probe = Some(now);
        let Ok(probe) = connect_udp_now(self.relay) else {
            return;
        };
        let (Ok(primary_addr), Ok(sending_addr), Ok(probe_addr)) = (
            st.primary.local_addr(),
            st.send_socket().local_addr(),
            probe.local_addr(),
        ) else {
            return;
        };
        match choose_path(primary_addr.ip(), sending_addr.ip(), probe_addr.ip()) {
            PathChoice::Keep => {}
            PathChoice::BackToPrimary => {
                log::info!("voip net: back on the call's original network");
                st.send_on_fallback = false;
            }
            PathChoice::MoveToNew => {
                log::info!("voip net: network changed, sending from the new one");
                st.fallback = Some(Arc::new(probe));
                st.send_on_fallback = true;
            }
        }
    }

    fn note_inbound(&self, st: &mut FlowState, on_fallback: bool, now: Instant) {
        st.errors_since = None;
        st.last_inbound = now;
        st.seen_inbound = true;
        // Answer from where the relay is talking to us.
        st.send_on_fallback = on_fallback;
        self.set_reconnecting(st, false);
    }
}

impl DialDatagram for ResilientRelayFlow {
    fn poll_send(&self, cx: &mut Context<'_>, buf: &[u8]) -> Poll<io::Result<usize>> {
        let mut st = self.lock();
        let now = Instant::now();
        if st.seen_inbound && now.duration_since(st.last_inbound) >= INBOUND_SILENCE {
            // Quiet without an error: still show it, and see if the phone moved networks.
            self.set_reconnecting(&mut st, true);
            self.probe_new_path(&mut st, now);
        }
        let socket = st.send_socket();
        match socket.poll_send(cx, buf) {
            Poll::Ready(Err(err)) if is_network_error(&err) => {
                if self.absorb_error(&mut st, &err, now) {
                    // Dropped, like any packet lost on the way. DTLS/SCTP cope with loss.
                    Poll::Ready(Ok(buf.len()))
                } else {
                    Poll::Ready(Err(err))
                }
            }
            other => other,
        }
    }

    fn poll_recv(&self, cx: &mut Context<'_>, buf: &mut ReadBuf<'_>) -> Poll<io::Result<()>> {
        for _ in 0..MAX_RECV_ERRORS_PER_POLL {
            let (primary, fallback) = {
                let st = self.lock();
                (Arc::clone(&st.primary), st.fallback.clone())
            };
            let mut swallowed = false;
            for (socket, on_fallback) in std::iter::once((primary, false))
                .chain(fallback.map(|f| (f, true)))
            {
                match socket.poll_recv(cx, buf) {
                    Poll::Ready(Ok(())) => {
                        self.note_inbound(&mut self.lock(), on_fallback, Instant::now());
                        return Poll::Ready(Ok(()));
                    }
                    Poll::Ready(Err(err)) if is_network_error(&err) => {
                        if !self.absorb_error(&mut self.lock(), &err, Instant::now()) {
                            return Poll::Ready(Err(err));
                        }
                        swallowed = true;
                    }
                    Poll::Ready(Err(err)) => return Poll::Ready(Err(err)),
                    Poll::Pending => {}
                }
            }
            if !swallowed {
                return Poll::Pending;
            }
            // A receive error is reported once; poll again so the socket arms its waker.
        }
        // Still erroring. The driver wakes this again on its next timer or outbound packet.
        Poll::Pending
    }

    fn local_addr(&self) -> io::Result<SocketAddr> {
        Ok(self.local)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::net::{IpAddr, Ipv4Addr};
    use std::sync::atomic::{AtomicUsize, Ordering};

    fn ip(last: u8) -> IpAddr {
        IpAddr::V4(Ipv4Addr::new(10, 0, 0, last))
    }

    #[test]
    fn network_errors_are_recognised_and_others_are_not() {
        for code in [1, 99, 100, 101, 105, 111, 113] {
            assert!(is_network_error(&io::Error::from_raw_os_error(code)), "errno {code}");
        }
        assert!(is_network_error(&io::Error::from(io::ErrorKind::ConnectionRefused)));
        assert!(!is_network_error(&io::Error::from(io::ErrorKind::InvalidInput)));
        assert!(!is_network_error(&io::Error::from(io::ErrorKind::BrokenPipe)));
    }

    #[test]
    fn same_address_means_wait_for_the_old_network() {
        assert_eq!(choose_path(ip(1), ip(1), ip(1)), PathChoice::Keep);
        assert_eq!(
            choose_path(ip(1), ip(1), IpAddr::V4(Ipv4Addr::UNSPECIFIED)),
            PathChoice::Keep
        );
    }

    #[test]
    fn new_address_moves_and_original_address_moves_back() {
        assert_eq!(choose_path(ip(1), ip(1), ip(2)), PathChoice::MoveToNew);
        assert_eq!(choose_path(ip(1), ip(2), ip(1)), PathChoice::BackToPrimary);
        assert_eq!(choose_path(ip(1), ip(2), ip(3)), PathChoice::MoveToNew);
    }

    fn counting_callback() -> (NetworkStateCallback, Arc<AtomicUsize>, Arc<AtomicUsize>) {
        let downs = Arc::new(AtomicUsize::new(0));
        let ups = Arc::new(AtomicUsize::new(0));
        let (d, u) = (Arc::clone(&downs), Arc::clone(&ups));
        let cb: NetworkStateCallback = Arc::new(move |reconnecting| {
            if reconnecting {
                d.fetch_add(1, Ordering::SeqCst);
            } else {
                u.fetch_add(1, Ordering::SeqCst);
            }
        });
        (cb, downs, ups)
    }

    #[tokio::test]
    async fn errors_inside_the_grace_window_become_packet_loss_and_recovery_is_reported() {
        let relay = UdpSocket::bind("127.0.0.1:0").await.unwrap();
        let relay_addr = relay.local_addr().unwrap();
        let (cb, downs, ups) = counting_callback();
        let flow = ResilientRelayFlow::new(relay_addr, connect_udp(relay_addr).await.unwrap(), cb).unwrap();

        let now = Instant::now();
        let err = io::Error::from_raw_os_error(101);
        assert!(flow.absorb_error(&mut flow.lock(), &err, now));
        assert!(flow.absorb_error(&mut flow.lock(), &err, now + Duration::from_secs(5)));
        assert_eq!(downs.load(Ordering::SeqCst), 1, "reported once, not per packet");

        // The relay talks again: the run of errors is over.
        relay.send_to(b"hello", flow.local).await.unwrap();
        let mut data = [0u8; 16];
        let mut read = ReadBuf::new(&mut data);
        std::future::poll_fn(|cx| flow.poll_recv(cx, &mut read)).await.unwrap();
        assert_eq!(read.filled(), b"hello");
        assert_eq!(ups.load(Ordering::SeqCst), 1);
        assert!(flow.lock().errors_since.is_none());
    }

    #[tokio::test]
    async fn errors_past_the_grace_window_end_the_call() {
        let relay = UdpSocket::bind("127.0.0.1:0").await.unwrap();
        let relay_addr = relay.local_addr().unwrap();
        let (cb, _, _) = counting_callback();
        let flow = ResilientRelayFlow::new(relay_addr, connect_udp(relay_addr).await.unwrap(), cb).unwrap();

        let start = Instant::now();
        let err = io::Error::from_raw_os_error(101);
        assert!(flow.absorb_error(&mut flow.lock(), &err, start));
        assert!(!flow.absorb_error(&mut flow.lock(), &err, start + NETWORK_GRACE));
    }

    #[tokio::test]
    async fn port_unreachable_from_a_vanished_relay_does_not_end_the_call() {
        let relay = UdpSocket::bind("127.0.0.1:0").await.unwrap();
        let relay_addr = relay.local_addr().unwrap();
        let (cb, downs, _) = counting_callback();
        let flow = ResilientRelayFlow::new(relay_addr, connect_udp(relay_addr).await.unwrap(), cb).unwrap();
        // Nothing listens there any more, so the OS answers our packets with port-unreachable,
        // which a connected socket reports as an error on its next send or receive.
        drop(relay);
        for _ in 0..3 {
            std::future::poll_fn(|cx| flow.poll_send(cx, b"x")).await.unwrap();
            tokio::time::sleep(Duration::from_millis(20)).await;
        }
        let mut data = [0u8; 16];
        let mut read = ReadBuf::new(&mut data);
        let waited = tokio::time::timeout(
            Duration::from_millis(200),
            std::future::poll_fn(|cx| flow.poll_recv(cx, &mut read)),
        )
        .await;
        assert!(waited.is_err(), "the error became silence, not the end of the call");
        assert_eq!(downs.load(Ordering::SeqCst), 1);
    }

    #[tokio::test]
    async fn a_healthy_flow_passes_datagrams_through_unchanged() {
        let relay = UdpSocket::bind("127.0.0.1:0").await.unwrap();
        let relay_addr = relay.local_addr().unwrap();
        let (cb, downs, _) = counting_callback();
        let flow = ResilientRelayFlow::new(relay_addr, connect_udp(relay_addr).await.unwrap(), cb).unwrap();

        let sent = std::future::poll_fn(|cx| flow.poll_send(cx, b"ping")).await.unwrap();
        assert_eq!(sent, 4);
        let mut data = [0u8; 16];
        let (n, from) = relay.recv_from(&mut data).await.unwrap();
        assert_eq!(&data[..n], b"ping");
        assert_eq!(from, flow.local);
        assert_eq!(downs.load(Ordering::SeqCst), 0);
    }
}
