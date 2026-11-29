use std::path::Path;
use std::sync::atomic::{AtomicU8, Ordering};
use std::sync::Arc;
use std::time::Duration;

use whatsapp_rust::bot::Bot;
use whatsapp_rust::features::{PresencePolicy, PresenceStatus};
use whatsapp_rust::pair::NATIVE_CAMERA_DEEP_LINK_PREFIX;
use whatsapp_rust::pair_code::PairCodeOptions;
use whatsapp_rust::store::{SqliteDatabase, SqliteDatabaseConfig};
use whatsapp_rust::wacore::client_profile::ClientProfile;
use whatsapp_rust::wacore::store::device::default_history_sync_config;
use whatsapp_rust::wacore::store::DevicePropsOverride;
use whatsapp_rust::waproto::whatsapp::client_payload::user_agent::Platform as UserAgentPlatform;
use whatsapp_rust::waproto::whatsapp::device_props::{AppVersion, PlatformType};

use crate::events::handle_sdk_event;
use crate::jid_helpers::canonical_jid_str;
use crate::meta_db::init_storage;
use crate::runtime::{now_secs, BridgeRuntime};

/// Companion pairing identity applied during registration and Noise handshakes.
///
/// WhatsApp gates live View-Once `<enc>` key delivery on `ClientPayload.user_agent.platform`
/// recorded when the companion first registers. Non-standard mobile profiles require QR pairing.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
#[repr(u8)]
pub enum PairingProfile {
    Standard = 0,
    AndroidCompanion = 1,
    AndroidHybrid = 2,
    IosHybrid = 3,
    BusinessAndroid = 4,
}

static ACTIVE_PAIRING_PROFILE: AtomicU8 = AtomicU8::new(PairingProfile::Standard as u8);

impl PairingProfile {
    pub fn from_u8(val: u8) -> Self {
        match val {
            1 => Self::AndroidCompanion,
            2 => Self::AndroidHybrid,
            3 => Self::IosHybrid,
            4 => Self::BusinessAndroid,
            _ => Self::Standard,
        }
    }

    pub fn from_wire(raw: &str) -> Self {
        match raw.trim().to_ascii_uppercase().as_str() {
            "ANDROID_COMPANION" | "ANDROID_BAILEYS" | "ANDROID" => Self::AndroidCompanion,
            "ANDROID_HYBRID" | "ANDROID_WEB" => Self::AndroidHybrid,
            "IOS_HYBRID" | "IOS" => Self::IosHybrid,
            "BUSINESS_ANDROID" | "BUSINESS" | "SMB_ANDROID" => Self::BusinessAndroid,
            _ => Self::Standard,
        }
    }

    pub const fn wire_name(self) -> &'static str {
        match self {
            Self::Standard => "STANDARD",
            Self::AndroidCompanion => "ANDROID_COMPANION",
            Self::AndroidHybrid => "ANDROID_HYBRID",
            Self::IosHybrid => "IOS_HYBRID",
            Self::BusinessAndroid => "BUSINESS_ANDROID",
        }
    }

    pub const fn is_view_once_compatible(self) -> bool {
        !matches!(self, Self::Standard)
    }

    pub fn device_props(self) -> DevicePropsOverride {
        let make_ver = |primary: u32, secondary: u32, tertiary: u32| {
            let mut v = AppVersion::default();
            v.primary = Some(primary);
            v.secondary = Some(secondary);
            v.tertiary = Some(tertiary);
            v
        };

        match self {
            Self::Standard => DevicePropsOverride::new()
                .with_os("Windows")
                .with_version(make_ver(10, 0, 0))
                .with_platform_type(PlatformType::CHROME),
            Self::AndroidCompanion => {
                // Matches Baileys PR #2201 (`Browsers.android('13')`) with `require_full_sync = false`.
                let mut history = default_history_sync_config();
                history.storage_quota_mb = Some(10240);
                history.support_call_log_history = Some(false);
                history.support_group_history = Some(false);
                history.support_manus_history = None;
                history.support_hatch_history = None;
                DevicePropsOverride::new()
                    .with_os("13")
                    .with_version(make_ver(10, 15, 7))
                    .with_platform_type(PlatformType::ANDROID_PHONE)
                    .with_require_full_sync(false)
                    .with_history_sync_config(history)
            }
            Self::AndroidHybrid => {
                // Mirrors the verified web_info + ANDROID_PHONE companion flow for personal accounts.
                DevicePropsOverride::new()
                    .with_os("Android")
                    .with_version(make_ver(10, 15, 7))
                    .with_platform_type(PlatformType::ANDROID_PHONE)
                    .with_require_full_sync(false)
            }
            Self::IosHybrid => {
                DevicePropsOverride::new()
                    .with_os("Mac OS")
                    .with_version(make_ver(10, 15, 7))
                    .with_platform_type(PlatformType::CHROME)
                    .with_require_full_sync(false)
            }
            Self::BusinessAndroid => {
                // Mirrors the verified Baileys #2782 WhatsApp Business (`SMB_ANDROID`) flow.
                DevicePropsOverride::new()
                    .with_os("Android")
                    .with_version(make_ver(10, 15, 7))
                    .with_platform_type(PlatformType::ANDROID_PHONE)
                    .with_require_full_sync(false)
            }
        }
    }

    pub fn client_profile(self) -> ClientProfile {
        let mut out = ClientProfile::web();
        match self {
            Self::Standard => {
                out.os_version = "10.0.0".to_string();
            }
            Self::AndroidCompanion => {
                out.user_agent_platform = UserAgentPlatform::ANDROID;
                out.os_version = "0.1".to_string();
                out.include_web_info = false;
                out.passive_login = true;
            }
            Self::AndroidHybrid => {
                out.user_agent_platform = UserAgentPlatform::ANDROID;
                out.os_version = "0.1".to_string();
                out.include_web_info = true;
                out.passive_login = false;
            }
            Self::IosHybrid => {
                out.user_agent_platform = UserAgentPlatform::IOS;
                out.os_version = "0.1".to_string();
                out.include_web_info = true;
                out.passive_login = false;
            }
            Self::BusinessAndroid => {
                out.user_agent_platform = UserAgentPlatform::SMB_ANDROID;
                out.os_version = "0.1".to_string();
                out.include_web_info = true;
                out.passive_login = false;
            }
        }
        out
    }

    /// Formats the scannable QR string matching WA Web / Baileys (`https://wa.me/settings/linked_devices#...`),
    /// rewriting the 5th companion client-type field from `,1` (`CHROME`) to `,9` (`OTHER_WEB_CLIENT`)
    /// for `AndroidCompanion` to match Baileys `Browsers.android('13')`.
    pub fn format_qr_payload(self, raw_code: &str) -> String {
        let base = raw_code.strip_prefix(NATIVE_CAMERA_DEEP_LINK_PREFIX).unwrap_or(raw_code);
        let rewritten = if self == Self::AndroidCompanion && base.matches(',').count() >= 4 {
            if let Some(prefix) = base.strip_suffix(",1") {
                format!("{prefix},9")
            } else {
                base.to_string()
            }
        } else {
            base.to_string()
        };
        format!("{NATIVE_CAMERA_DEEP_LINK_PREFIX}{rewritten}")
    }
}

pub fn set_active_pairing_profile(raw: &str) -> PairingProfile {
    let profile = PairingProfile::from_wire(raw);
    ACTIVE_PAIRING_PROFILE.store(profile as u8, Ordering::SeqCst);
    profile
}

pub fn current_pairing_profile() -> PairingProfile {
    PairingProfile::from_u8(ACTIVE_PAIRING_PROFILE.load(Ordering::Acquire))
}

/// Opens `filesDir/wa_rust.db`, initializes bridge metadata tables, builds the WhatsApp
/// `Bot` with the active pairing profile, and spawns the background event/socket loop.
pub async fn init_client(runtime: Arc<BridgeRuntime>, files_dir: String) -> Result<(), String> {
    if runtime.client_arc().is_some() {
        return Ok(());
    }

    *runtime.files_dir.write().unwrap_or_else(|e| e.into_inner()) = files_dir.clone();

    let db_path = Path::new(&files_dir).join("wa_rust.db");
    let db_url = db_path.to_string_lossy().into_owned();
    let db = SqliteDatabase::open(&db_url, SqliteDatabaseConfig::default().with_read_pool_size(1))
        .await
        .map_err(|e| format!("failed to open SQLite store {db_url}: {e}"))?;

    let backend = db.store(1);
    let shared = backend.shared();

    init_storage(&files_dir, &shared).await?;
    *runtime.shared_db.write().unwrap_or_else(|e| e.into_inner()) = Some(shared);

    let pairing_profile = current_pairing_profile();
    let rt_events = Arc::clone(&runtime);
    let bot = Bot::builder()
        .with_backend(backend)
        .with_presence_policy(PresencePolicy::Manual)
        .with_device_props(pairing_profile.device_props())
        .on_event(move |event, client| {
            let rt_clone = Arc::clone(&rt_events);
            async move {
                handle_sdk_event(rt_clone, event, client).await;
            }
        })
        .build()
        .await
        .map_err(|e| format!("failed to build whatsapp bot: {e}"))?;

    let client = bot.client();
    let client_profile = pairing_profile.client_profile();
    client.set_client_profile(client_profile).await;
    let snap = client.persistence_manager().get_device_snapshot();
    let is_logged_in = snap.pn.is_some() || snap.lid.is_some();
    runtime.logged_in.store(is_logged_in, Ordering::SeqCst);
    let own_jid = snap
        .pn
        .as_ref()
        .map(|j| canonical_jid_str(&j.to_string()))
        .or_else(|| snap.lid.as_ref().map(|j| canonical_jid_str(&j.to_string())))
        .unwrap_or_default();

    runtime.shutting_down.store(false, Ordering::SeqCst);
    runtime.terminal_stop.store(false, Ordering::SeqCst);
    runtime.rate_limit_until_unix.store(0, Ordering::SeqCst);

    *runtime.client.write().unwrap_or_else(|e| e.into_inner()) = Some(Arc::clone(&client));

    let handle = bot.spawn();
    *runtime
        .bot_handle
        .lock()
        .unwrap_or_else(|e| e.into_inner()) = Some(handle);
    runtime.emit_json(
        "ENGINE_READY",
        serde_json::json!({
            "ready": true,
            "isLoggedIn": is_logged_in,
            "ownJid": own_jid,
            "pairingProfile": pairing_profile.wire_name(),
        }),
    );
    runtime.emit_log(format!(
        "Rust whatsapp-rust client initialized (profile={})",
        pairing_profile.wire_name()
    ));
    Ok(())
}

pub async fn connect_client(runtime: &BridgeRuntime) -> Result<(), String> {
    if runtime.terminal_stop.load(Ordering::Acquire) {
        return Err("session halted by server verdict — re-link or update client".into());
    }
    let until = runtime.rate_limit_until_unix.load(Ordering::Acquire);
    if until > 0 && now_secs() < until {
        return Err("rate limited — waiting out server backoff".into());
    }
    let client = runtime
        .client_arc()
        .ok_or_else(|| "client not initialized".to_string())?;
    client.resume();
    if !client.is_socket_connected() {
        client.reconnect_immediately().await;
    }
    Ok(())
}

pub async fn disconnect_client(runtime: &BridgeRuntime) {
    if let Some(client) = runtime.client_arc() {
        client.pause().await;
    }
    runtime.connected.store(false, Ordering::SeqCst);
}

/// Cleanly halts the active account's Bot loop and releases SQLite handles so another account
/// or pairing profile can be opened inside the same process without restarting the app.
pub async fn shutdown_client(runtime: &BridgeRuntime) {
    runtime.shutting_down.store(true, Ordering::SeqCst);
    if let Some(abort) = runtime
        .bot_abort
        .write()
        .unwrap_or_else(|e| e.into_inner())
        .take()
    {
        abort.abort();
    }
    let handle_opt = runtime
        .bot_handle
        .lock()
        .unwrap_or_else(|e| e.into_inner())
        .take();
    let client_opt = runtime
        .client
        .write()
        .unwrap_or_else(|e| e.into_inner())
        .take();

    if let Some(handle) = handle_opt {
        let _ = tokio::time::timeout(Duration::from_secs(3), handle.shutdown()).await;
    } else if let Some(client) = client_opt {
        let _ = tokio::time::timeout(Duration::from_secs(3), client.shutdown()).await;
    }
    let _ = runtime
        .shared_db
        .write()
        .unwrap_or_else(|e| e.into_inner())
        .take();
    *runtime.files_dir.write().unwrap_or_else(|e| e.into_inner()) = String::new();
    runtime.voip.clear_all();
    runtime.connected.store(false, Ordering::SeqCst);
    runtime.logged_in.store(false, Ordering::SeqCst);
    runtime.terminal_stop.store(false, Ordering::SeqCst);
    runtime.rate_limit_until_unix.store(0, Ordering::SeqCst);
    runtime.contact_sync_active.store(false, Ordering::SeqCst);
    runtime.last_sync_unix.store(0, Ordering::SeqCst);
    runtime.last_verify_unix.store(0, Ordering::SeqCst);
    runtime
        .download_inflight
        .lock()
        .unwrap_or_else(|e| e.into_inner())
        .clear();
    runtime
        .wanted_media_ids
        .lock()
        .unwrap_or_else(|e| e.into_inner())
        .clear();
    runtime
        .peer_media_req_ms
        .lock()
        .unwrap_or_else(|e| e.into_inner())
        .clear();
    runtime
        .chat_ephemeral
        .write()
        .unwrap_or_else(|e| e.into_inner())
        .clear();
}

/// Best-effort deregistration from WhatsApp's Linked Devices list (capped at 4s so offline
/// devices never hang), followed by full Bot & SQLite handle teardown so `wa_rust.db` can be
/// cleanly wiped with zero session residue.
pub async fn logout_and_shutdown_client(runtime: &BridgeRuntime) {
    runtime.shutting_down.store(true, Ordering::SeqCst);
    if let Some(client) = runtime.client_arc() {
        let snap = client.persistence_manager().get_device_snapshot();
        if snap.pn.is_some() || snap.lid.is_some() {
            let _ = tokio::time::timeout(Duration::from_secs(4), client.logout()).await;
        }
    }
    shutdown_client(runtime).await;
    // Allow aborted tasks a brief tick to drop any remaining Arc<Client> / SQLite pool clones
    // before the caller deletes `wa_rust.db` and its WAL/SHM sidecars.
    tokio::time::sleep(Duration::from_millis(80)).await;
}

pub async fn reset_socket(runtime: &BridgeRuntime) {
    if runtime.terminal_stop.load(Ordering::Acquire) {
        return;
    }
    let until = runtime.rate_limit_until_unix.load(Ordering::Acquire);
    if until > 0 && now_secs() < until {
        return;
    }
    if let Some(client) = runtime.client_arc() {
        if client.is_socket_connected() {
            return;
        }
        client.resume();
        client.reconnect_immediately().await;
    }
}

pub async fn set_ghost_presence(runtime: &BridgeRuntime, enabled: bool) {
    runtime.ghost_presence.store(enabled, Ordering::SeqCst);
    if !runtime.connected.load(Ordering::Relaxed) {
        return;
    }
    if current_pairing_profile().client_profile().passive_login {
        return;
    }
    if let Some(client) = runtime.client_arc() {
        let status = if enabled {
            PresenceStatus::Unavailable
        } else {
            PresenceStatus::Available
        };
        let _ = client.presence().set(status).await;
    }
}

pub fn is_logged_in(runtime: &BridgeRuntime) -> bool {
    if let Some(client) = runtime.client_arc() {
        let snap = client.persistence_manager().get_device_snapshot();
        snap.pn.is_some() || snap.lid.is_some()
    } else {
        false
    }
}

pub fn is_connected(runtime: &BridgeRuntime) -> bool {
    runtime
        .client_arc()
        .is_some_and(|c| c.is_socket_connected() || runtime.connected.load(Ordering::Relaxed))
}

pub fn get_own_jid(runtime: &BridgeRuntime) -> String {
    let Some(client) = runtime.client_arc() else {
        return String::new();
    };
    let snap = client.persistence_manager().get_device_snapshot();
    snap.pn
        .as_ref()
        .map(|j| canonical_jid_str(&j.to_string()))
        .or_else(|| snap.lid.as_ref().map(|j| canonical_jid_str(&j.to_string())))
        .unwrap_or_default()
}

pub async fn pair_with_phone_number(runtime: &BridgeRuntime, phone: &str) -> Result<String, String> {
    if current_pairing_profile().is_view_once_compatible() {
        return Err(
            "View Once mode requires QR code linking (phone number pairing is disabled for mobile profiles)"
                .to_string(),
        );
    }
    runtime.terminal_stop.store(false, Ordering::SeqCst);
    runtime.rate_limit_until_unix.store(0, Ordering::SeqCst);
    let client = runtime
        .client_arc()
        .ok_or_else(|| "client not initialized".to_string())?;
    let digits: String = phone.chars().filter(|c| c.is_ascii_digit()).collect();
    if digits.len() < 7 {
        return Err("invalid phone number".to_string());
    }
    let opts = PairCodeOptions {
        phone_number: digits,
        show_push_notification: true,
        custom_code: None,
        ..Default::default()
    };
    client
        .pair_with_code(opts)
        .await
        .map_err(|e| format!("pair_with_code failed: {e}"))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn pairing_profile_wire_roundtrip_and_aliases() {
        assert_eq!(PairingProfile::from_wire("STANDARD"), PairingProfile::Standard);
        assert_eq!(PairingProfile::from_wire("unknown"), PairingProfile::Standard);
        assert_eq!(
            PairingProfile::from_wire("ANDROID_COMPANION"),
            PairingProfile::AndroidCompanion
        );
        assert_eq!(
            PairingProfile::from_wire("android_baileys"),
            PairingProfile::AndroidCompanion
        );
        assert_eq!(
            PairingProfile::from_wire("ANDROID_HYBRID"),
            PairingProfile::AndroidHybrid
        );
        assert_eq!(
            PairingProfile::from_wire("IOS_HYBRID"),
            PairingProfile::IosHybrid
        );
        assert_eq!(
            PairingProfile::from_wire("BUSINESS_ANDROID"),
            PairingProfile::BusinessAndroid
        );
    }

    #[test]
    fn android_companion_rewrites_qr_client_type_to_nine_only_for_five_field_codes() {
        let sample = "2@ref,noisePub==,idPub==,advKey==,1";
        assert_eq!(
            PairingProfile::AndroidCompanion.format_qr_payload(sample),
            format!("{NATIVE_CAMERA_DEEP_LINK_PREFIX}2@ref,noisePub==,idPub==,advKey==,9")
        );
        assert_eq!(
            PairingProfile::Standard.format_qr_payload(sample),
            format!("{NATIVE_CAMERA_DEEP_LINK_PREFIX}{sample}")
        );
        assert_eq!(
            PairingProfile::AndroidHybrid.format_qr_payload(sample),
            format!("{NATIVE_CAMERA_DEEP_LINK_PREFIX}{sample}")
        );
        assert_eq!(
            PairingProfile::IosHybrid.format_qr_payload(sample),
            format!("{NATIVE_CAMERA_DEEP_LINK_PREFIX}{sample}")
        );
        assert_eq!(
            PairingProfile::BusinessAndroid.format_qr_payload(sample),
            format!("{NATIVE_CAMERA_DEEP_LINK_PREFIX}{sample}")
        );
        let short = "2@ref,noisePub==,1";
        assert_eq!(
            PairingProfile::AndroidCompanion.format_qr_payload(short),
            format!("{NATIVE_CAMERA_DEEP_LINK_PREFIX}{short}")
        );
    }

    #[test]
    fn client_profiles_match_expected_view_once_handshake_flags() {
        let std_p = PairingProfile::Standard.client_profile();
        assert_eq!(std_p.user_agent_platform, UserAgentPlatform::WEB);
        assert!(std_p.include_web_info);
        assert!(!PairingProfile::Standard.is_view_once_compatible());

        let android_c = PairingProfile::AndroidCompanion.client_profile();
        assert_eq!(android_c.user_agent_platform, UserAgentPlatform::ANDROID);
        assert!(!android_c.include_web_info);
        assert!(android_c.passive_login);
        assert_eq!(android_c.os_version, "0.1");
        assert!(PairingProfile::AndroidCompanion.is_view_once_compatible());

        let android_h = PairingProfile::AndroidHybrid.client_profile();
        assert_eq!(android_h.user_agent_platform, UserAgentPlatform::ANDROID);
        assert!(android_h.include_web_info);
        assert!(!android_h.passive_login);

        let ios_h = PairingProfile::IosHybrid.client_profile();
        assert_eq!(ios_h.user_agent_platform, UserAgentPlatform::IOS);
        assert!(ios_h.include_web_info);
        assert!(!ios_h.passive_login);

        let biz = PairingProfile::BusinessAndroid.client_profile();
        assert_eq!(biz.user_agent_platform, UserAgentPlatform::SMB_ANDROID);
        assert!(biz.include_web_info);
        assert!(!biz.passive_login);
    }
}

