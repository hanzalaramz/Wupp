//! What Wupp knows about a business: that it is one, whether WhatsApp gave it a blue tick, and
//! whether it can be called.
//!
//! Every message from a business already says all of this, so it costs no request. Only a
//! business whose messages arrived before Wupp saved this is asked about, once, when its chat is
//! opened; the answer is kept, also when it turns out not to be a business.

use crate::jid_helpers::canonical_jid_str;
use crate::meta_db::get_contact_meta;
use crate::runtime::{now_millis, now_secs, BridgeRuntime};
use diesel::prelude::*;
use diesel::sql_types::{BigInt, Integer, Text};
use serde_json::json;
use whatsapp_rust::types::events::BusinessUpdateType;
use whatsapp_rust::types::message::MessageInfo;
use whatsapp_rust::wacore::stanza::business::{VerifiedLevel, VerifiedName};
use whatsapp_rust::wacore::store::error::StoreError;
use whatsapp_rust_sqlite_storage::SharedSqlite;

/// Who signs the name of a business on the API ("ent:wa"); WhatsApp shows no call buttons for
/// those. A shop using the WhatsApp Business phone app has "smb:wa" and can be called.
const API_ISSUER_PREFIX: &str = "ent:";

/// A lookup that failed isn't tried again for this long.
const LOOKUP_COOLDOWN_MS: i64 = 6 * 60 * 60 * 1000;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct Business {
    pub is_business: bool,
    /// WhatsApp checked this business and shows a blue tick by its name.
    pub verified: bool,
    pub callable: bool,
}

const NOT_A_BUSINESS: Business = Business { is_business: false, verified: false, callable: true };

#[derive(QueryableByName)]
struct Row {
    #[diesel(sql_type = Integer)]
    is_business: i32,
    #[diesel(sql_type = Integer)]
    verified: i32,
    #[diesel(sql_type = Integer)]
    callable: i32,
}

pub fn create_tables(conn: &mut SqliteConnection) -> Result<(), StoreError> {
    diesel::sql_query(
        "CREATE TABLE IF NOT EXISTS wa_business (
            jid TEXT PRIMARY KEY,
            is_business INTEGER NOT NULL,
            verified INTEGER NOT NULL,
            callable INTEGER NOT NULL,
            updated_at INTEGER NOT NULL
        )",
    )
    .execute(conn)
    .map_err(|e| StoreError::Database(Box::new(e)))?;
    Ok(())
}

/// Reads a business's signed name. `envelope_level` is the level on the message itself, for when
/// the name doesn't carry one. `None` when there is no readable name: then it proves nothing.
fn read(name: &VerifiedName, envelope_level: Option<&str>) -> Option<Business> {
    name.name.as_deref().map(str::trim).filter(|n| !n.is_empty())?;
    let verified = match &name.verified_level {
        Some(level) => *level == VerifiedLevel::High,
        None => envelope_level == Some("high"),
    };
    // With an unknown issuer, or none, there's no telling, so the call buttons stay.
    let callable = !name.issuer.as_deref().is_some_and(|i| i.starts_with(API_ISSUER_PREFIX));
    Some(Business { is_business: true, verified, callable })
}

/// Saves what a message says about the business that sent it.
pub async fn remember_sender(shared: &SharedSqlite, info: &MessageInfo, sender: &str, alt_sender: &str) {
    if info.source.is_from_me {
        return;
    }
    let found = info
        .verified_name
        .as_ref()
        .and_then(|name| read(name, info.verified_level.as_deref()));
    if let Some(business) = found {
        save(shared, &[sender, alt_sender], business).await;
    }
}

/// WhatsApp says a contact stopped being a business, or has a new business name. Returns whether
/// anything saved here changed. `jids` are the contact's phone number and hidden number.
pub async fn on_status_update(shared: &SharedSqlite, kind: &BusinessUpdateType, jids: &[&str]) -> bool {
    match kind {
        BusinessUpdateType::RemovedAsBusiness => {
            save(shared, jids, NOT_A_BUSINESS).await;
            true
        }
        // A person who became a business. The notice doesn't say if there's a blue tick; the
        // first message does. What is known about a business already is left alone.
        BusinessUpdateType::VerifiedNameChanged => {
            let mut changed = false;
            for jid in jids.iter().filter(|j| !j.is_empty()) {
                if load(shared, jid).await.is_some_and(|b| !b.is_business) {
                    save(shared, &[jid], Business { is_business: true, ..NOT_A_BUSINESS }).await;
                    changed = true;
                }
            }
            changed
        }
        _ => false,
    }
}

/// One row per id, so a chat is found by its phone number or its hidden number.
async fn save(shared: &SharedSqlite, jids: &[&str], business: Business) {
    for jid in jids.iter().filter(|j| !j.is_empty()) {
        let jid = jid.to_string();
        let now = now_secs();
        let _ = shared
            .run(move |conn| {
                // Written only when something changed: a shop's every message comes through here.
                diesel::sql_query(
                    "INSERT INTO wa_business (jid, is_business, verified, callable, updated_at)
                     VALUES (?1, ?2, ?3, ?4, ?5)
                     ON CONFLICT(jid) DO UPDATE SET
                        is_business = excluded.is_business,
                        verified = excluded.verified,
                        callable = excluded.callable,
                        updated_at = excluded.updated_at
                     WHERE is_business != excluded.is_business
                        OR verified != excluded.verified
                        OR callable != excluded.callable",
                )
                .bind::<Text, _>(jid)
                .bind::<Integer, _>(business.is_business as i32)
                .bind::<Integer, _>(business.verified as i32)
                .bind::<Integer, _>(business.callable as i32)
                .bind::<BigInt, _>(now)
                .execute(conn)
                .map_err(|e| StoreError::Database(Box::new(e)))?;
                Ok(())
            })
            .await;
    }
}

async fn load(shared: &SharedSqlite, jid: &str) -> Option<Business> {
    let jid = jid.to_string();
    shared
        .read(move |conn| {
            diesel::sql_query("SELECT is_business, verified, callable FROM wa_business WHERE jid = ?1")
                .bind::<Text, _>(jid)
                .get_result::<Row>(conn)
                .optional()
                .map_err(|e| StoreError::Database(Box::new(e)))
        })
        .await
        .ok()
        .flatten()
        .map(|r| Business {
            is_business: r.is_business != 0,
            verified: r.verified != 0,
            callable: r.callable != 0,
        })
}

/// What is known about a 1:1 chat, as JSON. `known` tells whether an answer is saved, so the app
/// only asks for a lookup (`may_ask`) when there is none.
pub async fn info_json(runtime: &BridgeRuntime, raw_jid: &str, may_ask: bool) -> String {
    let jid = canonical_jid_str(raw_jid);
    let Some(shared) = runtime.shared_db_arc() else {
        return "{}".into();
    };
    if !(jid.ends_with("@s.whatsapp.net") || jid.ends_with("@lid")) {
        return "{}".into();
    }
    if let Some(saved) = load(&shared, &jid).await {
        return to_json(saved);
    }
    if may_ask
        && let Some(asked) = ask(runtime, &shared, &jid).await
    {
        return to_json(asked);
    }
    // Older versions kept the signed name without the rest.
    match get_contact_meta(&shared, &jid).await {
        Some(row) if !row.business_name.is_empty() => {
            json!({ "business": true, "verified": false, "callable": true }).to_string()
        }
        _ => "{}".into(),
    }
}

async fn ask(runtime: &BridgeRuntime, shared: &SharedSqlite, jid: &str) -> Option<Business> {
    let client = runtime.client_arc()?;
    if !client.is_logged_in() || runtime.is_rate_limited() {
        return None;
    }
    if runtime.should_throttle_peer_media_req(&format!("biz:{jid}"), now_millis(), LOOKUP_COOLDOWN_MS) {
        return None;
    }
    let wanted = jid.parse().ok()?;
    let answer = client.contacts().get_user_info(&[wanted]).await.ok()?;
    let user = answer.into_values().next()?;
    let business = user
        .verified_name
        .as_ref()
        .and_then(|name| read(name, None))
        .unwrap_or(NOT_A_BUSINESS);
    save(shared, &[jid], business).await;
    Some(business)
}

fn to_json(b: Business) -> String {
    json!({
        "known": true,
        "business": b.is_business,
        "verified": b.verified,
        "callable": b.callable
    })
    .to_string()
}

#[cfg(test)]
mod tests {
    use super::*;
    use whatsapp_rust::store::{SqliteDatabase, SqliteDatabaseConfig};

    fn signed(issuer: Option<&str>, level: Option<VerifiedLevel>) -> VerifiedName {
        VerifiedName {
            name: Some("Nova".into()),
            serial: None,
            issuer: issuer.map(str::to_string),
            verified_level: level,
            certificate: None,
        }
    }

    #[test]
    fn only_a_high_level_gets_the_blue_tick() {
        let tick = |level, envelope| read(&signed(None, level), envelope).unwrap().verified;
        assert!(tick(Some(VerifiedLevel::High), None));
        assert!(!tick(Some(VerifiedLevel::Low), None));
        assert!(!tick(Some(VerifiedLevel::Unknown), None));
        assert!(tick(None, Some("high")));
        assert!(!tick(None, Some("low")));
        assert!(!tick(None, None));
        // The signed name's own level wins.
        assert!(!tick(Some(VerifiedLevel::Low), Some("high")));
    }

    #[test]
    fn only_api_businesses_lose_their_call_buttons() {
        let callable = |issuer| read(&signed(issuer, None), None).unwrap().callable;
        assert!(callable(Some("smb:wa")));
        assert!(!callable(Some("ent:wa")));
        assert!(callable(Some("")));
        assert!(callable(Some("new:wa")));
        assert!(callable(None));
    }

    #[test]
    fn a_name_that_cannot_be_read_proves_nothing() {
        let mut name = signed(Some("ent:wa"), Some(VerifiedLevel::High));
        name.name = None;
        assert_eq!(read(&name, Some("high")), None);
        name.name = Some("  ".into());
        assert_eq!(read(&name, None), None);
    }

    #[tokio::test]
    async fn a_message_is_remembered_under_both_numbers() {
        let dir = std::env::temp_dir().join(format!("wupp_business_test_{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&dir);
        std::fs::create_dir_all(&dir).unwrap();
        let db = SqliteDatabase::open(
            &dir.join("wa_rust.db").to_string_lossy(),
            SqliteDatabaseConfig::default().with_read_pool_size(1),
        )
        .await
        .expect("open test sqlite db");
        let shared = db.store(1).shared();
        shared.run(|conn| create_tables(conn)).await.unwrap();

        let mut info = MessageInfo::default();
        remember_sender(&shared, &info, "1@s.whatsapp.net", "2@lid").await;
        assert_eq!(load(&shared, "1@s.whatsapp.net").await, None, "not every sender is a business");

        info.verified_name = Some(Box::new(signed(Some("ent:wa"), Some(VerifiedLevel::High))));
        remember_sender(&shared, &info, "1@s.whatsapp.net", "2@lid").await;
        let shop = Business { is_business: true, verified: true, callable: false };
        assert_eq!(load(&shared, "1@s.whatsapp.net").await, Some(shop));
        assert_eq!(load(&shared, "2@lid").await, Some(shop));

        // A later message can change it, and your own messages say nothing about the chat.
        info.verified_name = Some(Box::new(signed(Some("smb:wa"), None)));
        remember_sender(&shared, &info, "1@s.whatsapp.net", "").await;
        assert_eq!(
            load(&shared, "1@s.whatsapp.net").await,
            Some(Business { is_business: true, verified: false, callable: true })
        );
        info.source.is_from_me = true;
        remember_sender(&shared, &info, "3@s.whatsapp.net", "").await;
        assert_eq!(load(&shared, "3@s.whatsapp.net").await, None);

        // WhatsApp says it stopped being a business, then that it is one again.
        let both = ["1@s.whatsapp.net", "2@lid"];
        assert!(!on_status_update(&shared, &BusinessUpdateType::VerifiedNameChanged, &both).await);
        assert_eq!(load(&shared, "2@lid").await, Some(shop), "a new name keeps the tick");
        assert!(!on_status_update(&shared, &BusinessUpdateType::ProfileUpdated, &both).await);
        assert!(on_status_update(&shared, &BusinessUpdateType::RemovedAsBusiness, &both).await);
        for jid in both {
            assert_eq!(load(&shared, jid).await, Some(NOT_A_BUSINESS));
        }
        assert!(on_status_update(&shared, &BusinessUpdateType::VerifiedNameChanged, &both).await);
        assert_eq!(
            load(&shared, "2@lid").await,
            Some(Business { is_business: true, verified: false, callable: true })
        );
        // Nobody asked about this one: a name alone doesn't answer whether it has a blue tick.
        assert!(!on_status_update(&shared, &BusinessUpdateType::VerifiedNameChanged, &["4@lid", ""]).await);
        assert_eq!(load(&shared, "4@lid").await, None);

        drop(shared);
        let _ = std::fs::remove_dir_all(&dir);
    }

    #[test]
    fn json_says_what_the_app_reads() {
        let person = to_json(NOT_A_BUSINESS);
        assert!(person.contains("\"known\":true") && person.contains("\"business\":false"));
        let shop = to_json(Business { is_business: true, verified: true, callable: false });
        assert!(shop.contains("\"verified\":true") && shop.contains("\"callable\":false"));
    }
}
