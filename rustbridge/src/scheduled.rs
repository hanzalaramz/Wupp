//! Scheduled messages other people send (WhatsApp's own "conditional reveal").
//!
//! WhatsApp delivers a scheduled message right away, but locked. The key comes later, in a
//! server notification at the scheduled time. Until then the message can't be read, so Wupp
//! used to see an empty "unknown" message and drop it.
//!
//! Here the locked copy is kept on the phone and hidden. When the reveal notification arrives
//! the copy is opened and handled like any new message, with its normal notification. Your
//! own scheduled messages (sent from the phone) carry their key already; they are opened once
//! their time has passed. A cancelled schedule is deleted.
//!
//! Nothing here sends anything: the envelope and the reveal notification both arrive on their
//! own, and opening uses only data already on the phone.

use std::sync::Arc;

use diesel::prelude::*;
use diesel::sql_types::{BigInt, Binary, Integer, Text};
use whatsapp_rust::types::events::ScheduledMessageRevealed;
use whatsapp_rust::types::message::{MessageInfo, MessageSource};
use whatsapp_rust::wacore::store::error::StoreError;
use whatsapp_rust::waproto::codec;
use whatsapp_rust::waproto::whatsapp as wa;
use whatsapp_rust::{ScheduledMessage, ScheduledRevealKey};
use whatsapp_rust_sqlite_storage::SharedSqlite;

use crate::jid_helpers::parse_jid_flexible;
use crate::messaging::normalize_message;
use crate::runtime::{now_secs, BridgeRuntime};

/// Locked copies nobody revealed (a cancelled schedule we never heard about) are dropped
/// after this long, so the table can't grow forever.
const ENVELOPE_MAX_AGE_SECS: i64 = 60 * 24 * 60 * 60;
/// A key that arrived before its message waits this long for it.
const EARLY_KEY_MAX_AGE_SECS: i64 = 14 * 24 * 60 * 60;

pub fn create_tables(conn: &mut SqliteConnection) -> Result<(), StoreError> {
    diesel::sql_query(
        "CREATE TABLE IF NOT EXISTS wa_scheduled_envelope (
            message_id TEXT PRIMARY KEY,
            reveal_key_id TEXT NOT NULL,
            chat_jid TEXT NOT NULL,
            sender_jid TEXT NOT NULL,
            sender_alt TEXT NOT NULL DEFAULT '',
            recipient_alt TEXT NOT NULL DEFAULT '',
            is_from_me INTEGER NOT NULL DEFAULT 0,
            is_group INTEGER NOT NULL DEFAULT 0,
            push_name TEXT NOT NULL DEFAULT '',
            scheduled_at INTEGER NOT NULL DEFAULT 0,
            envelope BLOB NOT NULL,
            reveal_key BLOB NOT NULL DEFAULT x'',
            created_at INTEGER NOT NULL
        )",
    )
    .execute(conn)
    .map_err(|e| StoreError::Database(Box::new(e)))?;
    diesel::sql_query(
        "CREATE INDEX IF NOT EXISTS idx_wa_scheduled_envelope_rkid
         ON wa_scheduled_envelope(reveal_key_id)",
    )
    .execute(conn)
    .map_err(|e| StoreError::Database(Box::new(e)))?;
    diesel::sql_query(
        "CREATE TABLE IF NOT EXISTS wa_scheduled_early_key (
            reveal_key_id TEXT PRIMARY KEY,
            reveal_key BLOB NOT NULL,
            scheduled_at INTEGER NOT NULL DEFAULT 0,
            created_at INTEGER NOT NULL
        )",
    )
    .execute(conn)
    .map_err(|e| StoreError::Database(Box::new(e)))?;
    Ok(())
}

#[derive(QueryableByName, Clone)]
struct EnvelopeRow {
    #[diesel(sql_type = Text)]
    message_id: String,
    #[diesel(sql_type = Text)]
    chat_jid: String,
    #[diesel(sql_type = Text)]
    sender_jid: String,
    #[diesel(sql_type = Text)]
    sender_alt: String,
    #[diesel(sql_type = Text)]
    recipient_alt: String,
    #[diesel(sql_type = Integer)]
    is_from_me: i32,
    #[diesel(sql_type = Integer)]
    is_group: i32,
    #[diesel(sql_type = Text)]
    push_name: String,
    #[diesel(sql_type = BigInt)]
    scheduled_at: i64,
    #[diesel(sql_type = Binary)]
    envelope: Vec<u8>,
    #[diesel(sql_type = Binary)]
    reveal_key: Vec<u8>,
}

#[derive(QueryableByName)]
struct EarlyKeyRow {
    #[diesel(sql_type = Binary)]
    reveal_key: Vec<u8>,
    #[diesel(sql_type = BigInt)]
    scheduled_at: i64,
}

const ENVELOPE_COLUMNS: &str = "message_id, chat_jid, sender_jid, sender_alt, recipient_alt,
    is_from_me, is_group, push_name, scheduled_at, envelope, reveal_key";

fn key_from_bytes(bytes: &[u8]) -> Option<ScheduledRevealKey> {
    let raw: [u8; 32] = bytes.try_into().ok()?;
    Some(ScheduledRevealKey::from_bytes(raw))
}

/// The reveal key id of a locked scheduled message, or `None` for any other message.
pub fn reveal_key_id_of(raw_msg: &wa::Message) -> Option<String> {
    ScheduledMessage::from_message(raw_msg).map(|m| m.reveal_key_id().to_string())
}

/// Keeps a locked scheduled message hidden until its key arrives. Returns `true` when the
/// message was a scheduled envelope, so the caller shows nothing for it now.
pub async fn hold_envelope(runtime: &Arc<BridgeRuntime>, info: &MessageInfo, raw_msg: &wa::Message) -> bool {
    let Some(reveal_key_id) = reveal_key_id_of(raw_msg) else {
        return false;
    };
    let Some(shared) = runtime.shared_db_arc() else {
        // Nowhere to keep it: still never show an empty bubble.
        return true;
    };
    let meta = info.meta_info.as_ref().and_then(|m| m.scheduled.as_deref());
    let scheduled_at = meta.map(|m| m.scheduled_at as i64).unwrap_or(0);
    let own_key = meta
        .and_then(|m| m.reveal_key.as_ref())
        .map(|k| k.as_bytes().to_vec())
        .unwrap_or_default();
    let row = EnvelopeRow {
        message_id: info.id.to_string(),
        chat_jid: info.source.chat.to_string(),
        sender_jid: info.source.sender.to_string(),
        sender_alt: info.source.sender_alt.as_ref().map(|j| j.to_string()).unwrap_or_default(),
        recipient_alt: info.source.recipient_alt.as_ref().map(|j| j.to_string()).unwrap_or_default(),
        is_from_me: info.source.is_from_me as i32,
        is_group: info.source.is_group as i32,
        push_name: info.push_name.to_string(),
        scheduled_at,
        envelope: codec::message_to_vec(raw_msg),
        reveal_key: own_key,
    };
    if let Err(e) = save_envelope(&shared, row.clone(), &reveal_key_id).await {
        runtime.emit_log(format!("[SCHEDULED] keep envelope failed: {e}"));
        return true;
    }
    runtime.emit_log(format!(
        "[SCHEDULED] holding scheduled message fromMe={} at={scheduled_at}",
        row.is_from_me != 0
    ));

    // The key may already be here (it arrived first), or it is our own message whose time has
    // passed (for example synced late).
    if let Some(early) = take_early_key(&shared, &reveal_key_id).await {
        if let Some(key) = key_from_bytes(&early.reveal_key) {
            let at = if early.scheduled_at > 0 { early.scheduled_at } else { row.scheduled_at };
            open_and_emit(runtime, &shared, row, &key, at).await;
        }
    } else if row.is_from_me != 0
        && row.scheduled_at > 0
        && row.scheduled_at <= now_secs()
        && let Some(key) = key_from_bytes(&row.reveal_key)
    {
        let at = row.scheduled_at;
        open_and_emit(runtime, &shared, row, &key, at).await;
    }
    true
}

/// The server released the key for a scheduled message: open it and show it.
pub async fn on_revealed(runtime: &Arc<BridgeRuntime>, revealed: &ScheduledMessageRevealed) {
    let Some(shared) = runtime.shared_db_arc() else {
        return;
    };
    let reveal_key_id = revealed.reveal_key_id.to_string();
    let scheduled_at = revealed.scheduled_at.map(|t| t as i64).unwrap_or(0);
    let rows = envelopes_for_key(&shared, &reveal_key_id).await;
    if rows.is_empty() {
        // Key first, message later: keep the key until the message shows up.
        let _ = save_early_key(&shared, &reveal_key_id, revealed.reveal_key.as_bytes(), scheduled_at).await;
        runtime.emit_log("[SCHEDULED] reveal arrived before its message; key kept");
        return;
    }
    for row in rows {
        let at = if scheduled_at > 0 { scheduled_at } else { row.scheduled_at };
        open_and_emit(runtime, &shared, row, &revealed.reveal_key, at).await;
    }
}

/// The sender cancelled a scheduled message: forget the locked copy.
pub async fn drop_unscheduled(runtime: &Arc<BridgeRuntime>, target_message_id: &str) {
    if target_message_id.is_empty() {
        return;
    }
    let Some(shared) = runtime.shared_db_arc() else {
        return;
    };
    let id = target_message_id.to_string();
    let _ = shared
        .run(move |conn| {
            diesel::sql_query("DELETE FROM wa_scheduled_envelope WHERE message_id = ?1")
                .bind::<Text, _>(id)
                .execute(conn)
                .map_err(|e| StoreError::Database(Box::new(e)))?;
            Ok(())
        })
        .await;
}

/// On connect: open your own scheduled messages whose time has passed, and clear out
/// copies and keys that waited too long.
pub async fn release_due_and_prune(runtime: &Arc<BridgeRuntime>) {
    let Some(shared) = runtime.shared_db_arc() else {
        return;
    };
    let now = now_secs();
    let sql = format!(
        "SELECT {ENVELOPE_COLUMNS} FROM wa_scheduled_envelope
         WHERE is_from_me = 1 AND length(reveal_key) = 32 AND scheduled_at > 0 AND scheduled_at <= ?1"
    );
    let due = shared
        .read(move |conn| {
            diesel::sql_query(sql)
                .bind::<BigInt, _>(now)
                .load::<EnvelopeRow>(conn)
                .map_err(|e| StoreError::Database(Box::new(e)))
        })
        .await
        .unwrap_or_default();
    for row in due {
        if let Some(key) = key_from_bytes(&row.reveal_key) {
            let at = row.scheduled_at;
            open_and_emit(runtime, &shared, row, &key, at).await;
        }
    }
    let _ = shared
        .run(move |conn| {
            diesel::sql_query("DELETE FROM wa_scheduled_envelope WHERE created_at < ?1")
                .bind::<BigInt, _>(now - ENVELOPE_MAX_AGE_SECS)
                .execute(conn)
                .map_err(|e| StoreError::Database(Box::new(e)))?;
            diesel::sql_query("DELETE FROM wa_scheduled_early_key WHERE created_at < ?1")
                .bind::<BigInt, _>(now - EARLY_KEY_MAX_AGE_SECS)
                .execute(conn)
                .map_err(|e| StoreError::Database(Box::new(e)))?;
            Ok(())
        })
        .await;
}

/// Rebuilds the message's details from the saved copy, so it goes through the usual path.
fn rebuild_info(row: &EnvelopeRow, shown_at_secs: i64) -> Option<MessageInfo> {
    let chat = parse_jid_flexible(&row.chat_jid).ok()?;
    let source = MessageSource {
        sender: parse_jid_flexible(&row.sender_jid).unwrap_or_else(|_| chat.clone()),
        chat,
        is_from_me: row.is_from_me != 0,
        is_group: row.is_group != 0,
        sender_alt: parse_jid_flexible(&row.sender_alt).ok(),
        recipient_alt: parse_jid_flexible(&row.recipient_alt).ok(),
        ..Default::default()
    };
    Some(MessageInfo {
        source,
        id: row.message_id.as_str().into(),
        push_name: row.push_name.as_str().into(),
        timestamp: whatsapp_rust::wacore::time::from_secs_or_now(if shown_at_secs > 0 {
            shown_at_secs
        } else {
            now_secs()
        }),
        ..Default::default()
    })
}

async fn open_and_emit(
    runtime: &Arc<BridgeRuntime>,
    shared: &SharedSqlite,
    row: EnvelopeRow,
    key: &ScheduledRevealKey,
    shown_at_secs: i64,
) {
    let message_id = row.message_id.clone();
    let opened = codec::message_decode(&row.envelope)
        .ok()
        .and_then(|envelope| ScheduledMessage::from_message(&envelope).map(|m| m.open(key)));
    match opened {
        Some(Ok(message)) => {
            if let Some(info) = rebuild_info(&row, shown_at_secs) {
                // Boxed: normalize_message is what brought us here.
                let _ = Box::pin(normalize_message(runtime, &info, &message, false)).await;
                runtime.emit_log("[SCHEDULED] scheduled message revealed and shown");
            }
            delete_envelope(shared, &message_id).await;
        }
        Some(Err(e)) => {
            // Wrong or damaged key: keep the copy; a correct reveal may still come.
            runtime.emit_log(format!("[SCHEDULED] could not open scheduled message: {e}"));
        }
        None => {
            delete_envelope(shared, &message_id).await;
        }
    }
}

async fn save_envelope(shared: &SharedSqlite, row: EnvelopeRow, reveal_key_id: &str) -> Result<(), String> {
    let rkid = reveal_key_id.to_string();
    let now = now_secs();
    shared
        .run(move |conn| {
            diesel::sql_query(
                "INSERT INTO wa_scheduled_envelope (
                    message_id, reveal_key_id, chat_jid, sender_jid, sender_alt, recipient_alt,
                    is_from_me, is_group, push_name, scheduled_at, envelope, reveal_key, created_at
                ) VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, ?10, ?11, ?12, ?13)
                ON CONFLICT(message_id) DO UPDATE SET
                    reveal_key_id = excluded.reveal_key_id,
                    scheduled_at = CASE WHEN excluded.scheduled_at > 0 THEN excluded.scheduled_at ELSE wa_scheduled_envelope.scheduled_at END,
                    envelope = excluded.envelope,
                    reveal_key = CASE WHEN length(excluded.reveal_key) > 0 THEN excluded.reveal_key ELSE wa_scheduled_envelope.reveal_key END",
            )
            .bind::<Text, _>(&row.message_id)
            .bind::<Text, _>(&rkid)
            .bind::<Text, _>(&row.chat_jid)
            .bind::<Text, _>(&row.sender_jid)
            .bind::<Text, _>(&row.sender_alt)
            .bind::<Text, _>(&row.recipient_alt)
            .bind::<Integer, _>(row.is_from_me)
            .bind::<Integer, _>(row.is_group)
            .bind::<Text, _>(&row.push_name)
            .bind::<BigInt, _>(row.scheduled_at)
            .bind::<Binary, _>(&row.envelope)
            .bind::<Binary, _>(&row.reveal_key)
            .bind::<BigInt, _>(now)
            .execute(conn)
            .map_err(|e| StoreError::Database(Box::new(e)))?;
            Ok(())
        })
        .await
        .map_err(|e| e.to_string())
}

async fn envelopes_for_key(shared: &SharedSqlite, reveal_key_id: &str) -> Vec<EnvelopeRow> {
    let rkid = reveal_key_id.to_string();
    let sql = format!("SELECT {ENVELOPE_COLUMNS} FROM wa_scheduled_envelope WHERE reveal_key_id = ?1");
    shared
        .read(move |conn| {
            diesel::sql_query(sql)
                .bind::<Text, _>(rkid)
                .load::<EnvelopeRow>(conn)
                .map_err(|e| StoreError::Database(Box::new(e)))
        })
        .await
        .unwrap_or_default()
}

async fn delete_envelope(shared: &SharedSqlite, message_id: &str) {
    let id = message_id.to_string();
    let _ = shared
        .run(move |conn| {
            diesel::sql_query("DELETE FROM wa_scheduled_envelope WHERE message_id = ?1")
                .bind::<Text, _>(id)
                .execute(conn)
                .map_err(|e| StoreError::Database(Box::new(e)))?;
            Ok(())
        })
        .await;
}

async fn save_early_key(
    shared: &SharedSqlite,
    reveal_key_id: &str,
    key: &[u8; 32],
    scheduled_at: i64,
) -> Result<(), String> {
    let rkid = reveal_key_id.to_string();
    let bytes = key.to_vec();
    let now = now_secs();
    shared
        .run(move |conn| {
            diesel::sql_query(
                "INSERT OR REPLACE INTO wa_scheduled_early_key (reveal_key_id, reveal_key, scheduled_at, created_at)
                 VALUES (?1, ?2, ?3, ?4)",
            )
            .bind::<Text, _>(rkid)
            .bind::<Binary, _>(bytes)
            .bind::<BigInt, _>(scheduled_at)
            .bind::<BigInt, _>(now)
            .execute(conn)
            .map_err(|e| StoreError::Database(Box::new(e)))?;
            Ok(())
        })
        .await
        .map_err(|e| e.to_string())
}

async fn take_early_key(shared: &SharedSqlite, reveal_key_id: &str) -> Option<EarlyKeyRow> {
    let rkid = reveal_key_id.to_string();
    let rkid_del = rkid.clone();
    let row = shared
        .read(move |conn| {
            diesel::sql_query(
                "SELECT reveal_key, scheduled_at FROM wa_scheduled_early_key WHERE reveal_key_id = ?1 LIMIT 1",
            )
            .bind::<Text, _>(rkid)
            .get_result::<EarlyKeyRow>(conn)
            .optional()
            .map_err(|e| StoreError::Database(Box::new(e)))
        })
        .await
        .ok()
        .flatten()?;
    let _ = shared
        .run(move |conn| {
            diesel::sql_query("DELETE FROM wa_scheduled_early_key WHERE reveal_key_id = ?1")
                .bind::<Text, _>(rkid_del)
                .execute(conn)
                .map_err(|e| StoreError::Database(Box::new(e)))?;
            Ok(())
        })
        .await;
    Some(row)
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sealed_text(text: &str) -> (wa::Message, ScheduledRevealKey) {
        let mut inner = wa::Message::default();
        inner.conversation = Some(text.to_string());
        let sealed = whatsapp_rust::wacore::scheduled::seal(inner, "rk-1".into(), &mut rand::rng())
            .expect("seal");
        (sealed.message, sealed.reveal_key)
    }

    #[test]
    fn envelope_is_recognised_and_opens_with_its_key() {
        let (envelope, key) = sealed_text("see you at 9");
        assert_eq!(reveal_key_id_of(&envelope).as_deref(), Some("rk-1"));

        // Saved and read back the way the bridge keeps it.
        let stored = codec::message_to_vec(&envelope);
        let restored = codec::message_decode(&stored).expect("decode");
        let opened = ScheduledMessage::from_message(&restored)
            .expect("still an envelope")
            .open(key_from_bytes(key.as_bytes()).as_ref().expect("key"))
            .expect("open");
        assert_eq!(opened.conversation.as_deref(), Some("see you at 9"));
    }

    #[test]
    fn wrong_key_does_not_open() {
        let (envelope, _) = sealed_text("secret");
        let wrong = ScheduledRevealKey::from_bytes([7; 32]);
        assert!(ScheduledMessage::from_message(&envelope).unwrap().open(&wrong).is_err());
    }

    #[test]
    fn ordinary_messages_are_not_held() {
        let mut plain = wa::Message::default();
        plain.conversation = Some("hi".into());
        assert!(reveal_key_id_of(&plain).is_none());
    }

    #[test]
    fn rebuilt_details_use_the_scheduled_time() {
        let row = EnvelopeRow {
            message_id: "ABC".into(),
            chat_jid: "123@s.whatsapp.net".into(),
            sender_jid: "123@s.whatsapp.net".into(),
            sender_alt: String::new(),
            recipient_alt: String::new(),
            is_from_me: 0,
            is_group: 0,
            push_name: "Ali".into(),
            scheduled_at: 1_800_000_000,
            envelope: Vec::new(),
            reveal_key: Vec::new(),
        };
        let info = rebuild_info(&row, row.scheduled_at).expect("info");
        assert_eq!(info.id.as_str(), "ABC");
        assert_eq!(info.timestamp.as_millis(), 1_800_000_000_000);
        assert!(!info.source.is_from_me);
        assert_eq!(info.source.chat.to_string(), "123@s.whatsapp.net");
    }
}
