//! Business messages with buttons, lists and cards ("interactive" messages).
//!
//! Banks, shops, airlines and delivery services send messages with buttons: quick replies,
//! "Visit website", "Copy code", "Call us", or a "View options" list. Wupp used to drop these
//! without a trace. This reads what can be shown (text, button labels, links, codes, list rows)
//! into one simple card for the app.
//!
//! Nothing here talks to WhatsApp. Links, codes and phone numbers are only passed on; the app
//! opens a link, copies a code or offers to call when the person taps the button. Replying with
//! a button or list choice is not done here, so those are shown but sent from the phone.
//!
//! Business JSON (native flow buttons) is read for a few known fields only. Anything else in it,
//! like form or payment data, is never passed on.

use serde_json::{json, Value};
use whatsapp_rust::waproto::whatsapp as wa;

const MAX_TEXT_CHARS: usize = 4096;
const MAX_LINE_CHARS: usize = 256;
const MAX_LABEL_CHARS: usize = 120;
const MAX_URL_CHARS: usize = 2048;
const MAX_CODE_CHARS: usize = 256;
const MAX_BUTTONS: usize = 12;
const MAX_SECTIONS: usize = 10;
const MAX_ROWS: usize = 50;
const MAX_CARDS: usize = 10;
const MAX_PARAMS_JSON_BYTES: usize = 64 * 1024;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ButtonKind {
    /// A quick reply. Shown, but answered from the phone.
    Reply,
    /// Opens a web link.
    Url,
    /// Copies a code (often a one-time password) on this phone.
    Copy,
    /// Offers to call a phone number.
    Call,
    /// Anything else (forms, payments, sharing a location...). Works on the phone only.
    Other,
}

impl ButtonKind {
    fn as_str(self) -> &'static str {
        match self {
            ButtonKind::Reply => "reply",
            ButtonKind::Url => "url",
            ButtonKind::Copy => "copy",
            ButtonKind::Call => "call",
            ButtonKind::Other => "other",
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Button {
    pub kind: ButtonKind,
    pub label: String,
    /// The link, code or phone digits, depending on [`ButtonKind`]. Empty for the others.
    pub value: String,
}

#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct ListRow {
    pub title: String,
    pub description: String,
}

#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct ListSection {
    pub title: String,
    pub rows: Vec<ListRow>,
}

#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct OptionList {
    /// The text on the button that opens the list ("View options"). May be empty.
    pub button: String,
    pub sections: Vec<ListSection>,
}

#[derive(Debug, Clone, Default, PartialEq, Eq)]
pub struct Card {
    pub header: String,
    pub body: String,
    pub footer: String,
    pub buttons: Vec<Button>,
    pub list: Option<OptionList>,
    /// Side-scrolling cards (a "carousel"), each with its own text and buttons.
    pub cards: Vec<Card>,
    /// Parts of the message this can't show (forms, shop items, a video or document at the top,
    /// carousel pictures, more buttons than fit). The app says to open the phone for those.
    pub needs_phone: bool,
}

/// Whether `base` is a business message with buttons, a list or cards.
pub fn is_interactive(base: &wa::Message) -> bool {
    base.interactive_message.is_set()
        || base.buttons_message.is_set()
        || base.list_message.is_set()
        || base.template_message.is_set()
}

/// Reads a business message with buttons, a list or cards. `None` for any other message.
pub fn extract(base: &wa::Message) -> Option<Card> {
    if let Some(m) = base.interactive_message.as_option() {
        Some(from_interactive(m, 0))
    } else if let Some(m) = base.buttons_message.as_option() {
        Some(from_buttons(m))
    } else if let Some(m) = base.list_message.as_option() {
        Some(from_list(m))
    } else {
        base.template_message.as_option().map(from_template)
    }
}

/// The answer someone picked from buttons or a list (usually the user, from their phone).
/// It is shown as a normal text message.
pub fn response_text(base: &wa::Message) -> Option<String> {
    use wa::message::buttons_response_message::Response;
    let text = if let Some(r) = base.buttons_response_message.as_option() {
        match &r.response {
            Some(Response::SelectedDisplayText(t)) => clean_text(t, MAX_TEXT_CHARS),
            _ => String::new(),
        }
    } else if let Some(r) = base.list_response_message.as_option() {
        let title = clean_line(r.title.as_deref().unwrap_or(""), MAX_LINE_CHARS);
        let description = clean_text(r.description.as_deref().unwrap_or(""), MAX_TEXT_CHARS);
        join_non_empty(&[title.as_str(), description.as_str()], "\n")
    } else if let Some(r) = base.template_button_reply_message.as_option() {
        clean_text(r.selected_display_text.as_deref().unwrap_or(""), MAX_TEXT_CHARS)
    } else if let Some(r) = base.interactive_response_message.as_option() {
        clean_text(
            r.body.as_option().and_then(|b| b.text.as_deref()).unwrap_or(""),
            MAX_TEXT_CHARS,
        )
    } else {
        return None;
    };
    (!text.is_empty()).then_some(text)
}

/// Text for the reply bar when someone replies to a business message.
pub fn quote_text(base: &wa::Message) -> String {
    extract(base)
        .map(|c| c.summary())
        .or_else(|| response_text(base))
        .unwrap_or_default()
}

/// The picture at the top of the message, if it has one. It downloads like a normal photo.
pub fn header_image(base: &wa::Message) -> Option<&wa::message::ImageMessage> {
    use wa::message::buttons_message::Header;
    use wa::message::interactive_message::header::Media;
    use wa::message::template_message::hydrated_four_row_template::Title;
    if let Some(m) = interactive_envelope(base) {
        return match m.header.as_option().and_then(|h| h.media.as_ref()) {
            Some(Media::ImageMessage(img)) => Some(&**img),
            _ => None,
        };
    }
    if let Some(m) = base.buttons_message.as_option() {
        return match &m.header {
            Some(Header::ImageMessage(img)) => Some(&**img),
            _ => None,
        };
    }
    match hydrated_template(base).and_then(|t| t.title.as_ref()) {
        Some(Title::ImageMessage(img)) => Some(&**img),
        _ => None,
    }
}

/// The small preview picture that came inside the message for its top picture.
pub fn header_thumbnail(base: &wa::Message) -> Option<&[u8]> {
    use wa::message::interactive_message::header::Media;
    if let Some(img) = header_image(base) {
        return img.jpeg_thumbnail.as_deref();
    }
    match interactive_envelope(base)?.header.as_option()?.media.as_ref()? {
        Media::JpegThumbnail(bytes) => Some(bytes.as_slice()),
        _ => None,
    }
}

/// The message's own interactive part, including one sent inside a template.
fn interactive_envelope(base: &wa::Message) -> Option<&wa::message::InteractiveMessage> {
    use wa::message::template_message::Format;
    if let Some(m) = base.interactive_message.as_option() {
        return Some(m);
    }
    match &base.template_message.as_option()?.format {
        Some(Format::InteractiveMessageTemplate(m)) => Some(&**m),
        _ => None,
    }
}

fn hydrated_template(
    base: &wa::Message,
) -> Option<&wa::message::template_message::HydratedFourRowTemplate> {
    use wa::message::template_message::Format;
    let m = base.template_message.as_option()?;
    if let Some(t) = m.hydrated_template.as_option() {
        return Some(t);
    }
    match &m.format {
        Some(Format::HydratedFourRowTemplate(t)) => Some(&**t),
        _ => None,
    }
}

fn from_template(m: &wa::message::TemplateMessage) -> Card {
    use wa::message::template_message::Format;
    if let Some(t) = m.hydrated_template.as_option() {
        return from_hydrated(t);
    }
    match &m.format {
        Some(Format::HydratedFourRowTemplate(t)) => from_hydrated(t),
        Some(Format::InteractiveMessageTemplate(i)) => from_interactive(i, 0),
        // A template that isn't filled in only has placeholders, not the real text.
        _ => Card {
            needs_phone: true,
            ..Card::default()
        },
    }
}

fn from_hydrated(t: &wa::message::template_message::HydratedFourRowTemplate) -> Card {
    use wa::hydrated_template_button::HydratedButton;
    use wa::message::template_message::hydrated_four_row_template::Title;
    let mut card = Card::default();
    match &t.title {
        Some(Title::HydratedTitleText(title)) => card.header = clean_line(title, MAX_LINE_CHARS),
        Some(Title::ImageMessage(_)) | None => {}
        Some(_) => card.needs_phone = true,
    }
    card.body = clean_text(t.hydrated_content_text.as_deref().unwrap_or(""), MAX_TEXT_CHARS);
    card.footer = clean_line(t.hydrated_footer_text.as_deref().unwrap_or(""), MAX_LINE_CHARS);
    for b in &t.hydrated_buttons {
        match &b.hydrated_button {
            Some(HydratedButton::QuickReplyButton(r)) => {
                card.push_button(ButtonKind::Reply, r.display_text.as_deref(), None)
            }
            Some(HydratedButton::UrlButton(u)) => {
                card.push_button(ButtonKind::Url, u.display_text.as_deref(), u.url.as_deref())
            }
            Some(HydratedButton::CallButton(c)) => card.push_button(
                ButtonKind::Call,
                c.display_text.as_deref(),
                c.phone_number.as_deref(),
            ),
            _ => card.needs_phone = true,
        }
    }
    card
}

fn from_buttons(m: &wa::message::ButtonsMessage) -> Card {
    use wa::message::buttons_message::button::Type;
    use wa::message::buttons_message::Header;
    let mut card = Card::default();
    match &m.header {
        Some(Header::Text(title)) => card.header = clean_line(title, MAX_LINE_CHARS),
        Some(Header::ImageMessage(_)) | None => {}
        Some(_) => card.needs_phone = true,
    }
    card.body = clean_text(m.content_text.as_deref().unwrap_or(""), MAX_TEXT_CHARS);
    card.footer = clean_line(m.footer_text.as_deref().unwrap_or(""), MAX_LINE_CHARS);
    for b in &m.buttons {
        let label = b.button_text.as_option().and_then(|t| t.display_text.as_deref());
        let has_label = label.is_some_and(|l| !l.trim().is_empty());
        if let Some(flow) = b.native_flow_info.as_option()
            && (matches!(b.r#type, Some(Type::NATIVE_FLOW)) || !has_label)
        {
            card.push_native(flow.name.as_deref(), flow.params_json.as_deref());
        } else {
            card.push_button(ButtonKind::Reply, label, None);
        }
    }
    card
}

fn from_list(m: &wa::message::ListMessage) -> Card {
    use wa::message::list_message::ListType;
    let mut card = Card {
        header: clean_line(m.title.as_deref().unwrap_or(""), MAX_LINE_CHARS),
        body: clean_text(m.description.as_deref().unwrap_or(""), MAX_TEXT_CHARS),
        footer: clean_line(m.footer_text.as_deref().unwrap_or(""), MAX_LINE_CHARS),
        ..Card::default()
    };
    if matches!(m.list_type, Some(ListType::PRODUCT_LIST)) || m.product_list_info.is_set() {
        card.needs_phone = true;
    }
    let sections = m
        .sections
        .iter()
        .map(|s| ListSection {
            title: clean_line(s.title.as_deref().unwrap_or(""), MAX_LINE_CHARS),
            rows: s
                .rows
                .iter()
                .map(|r| ListRow {
                    title: clean_line(r.title.as_deref().unwrap_or(""), MAX_LINE_CHARS),
                    description: clean_line(r.description.as_deref().unwrap_or(""), MAX_LINE_CHARS),
                })
                .collect(),
        })
        .collect();
    card.set_list(m.button_text.as_deref(), sections);
    card
}

fn from_interactive(m: &wa::message::InteractiveMessage, depth: usize) -> Card {
    use wa::message::interactive_message::header::Media;
    use wa::message::interactive_message::InteractiveMessage as Kind;
    let mut card = Card::default();
    if let Some(h) = m.header.as_option() {
        let title = clean_line(h.title.as_deref().unwrap_or(""), MAX_LINE_CHARS);
        let subtitle = clean_line(h.subtitle.as_deref().unwrap_or(""), MAX_LINE_CHARS);
        card.header = join_non_empty(&[title.as_str(), subtitle.as_str()], "\n");
        match &h.media {
            // Only the top picture of the message itself is shown; carousel pictures aren't yet.
            Some(Media::ImageMessage(_)) | Some(Media::JpegThumbnail(_)) => {
                if depth > 0 {
                    card.needs_phone = true;
                }
            }
            None => {
                if h.has_media_attachment == Some(true) {
                    card.needs_phone = true;
                }
            }
            Some(_) => card.needs_phone = true,
        }
        if h.bloks_widget.is_set() {
            card.needs_phone = true;
        }
    }
    card.body = clean_text(
        m.body.as_option().and_then(|b| b.text.as_deref()).unwrap_or(""),
        MAX_TEXT_CHARS,
    );
    if let Some(f) = m.footer.as_option() {
        card.footer = clean_line(f.text.as_deref().unwrap_or(""), MAX_LINE_CHARS);
        if f.media.is_some() {
            card.needs_phone = true;
        }
    }
    if m.bloks_widget.is_set() {
        card.needs_phone = true;
    }
    match &m.interactive_message {
        Some(Kind::NativeFlowMessage(flow)) => {
            for b in &flow.buttons {
                card.push_native(b.name.as_deref(), b.button_params_json.as_deref());
            }
        }
        Some(Kind::CarouselMessage(carousel)) if depth == 0 => {
            for (i, child) in carousel.cards.iter().enumerate() {
                if i >= MAX_CARDS {
                    card.needs_phone = true;
                    break;
                }
                let sub = from_interactive(child, depth + 1);
                card.needs_phone |= sub.needs_phone;
                card.cards.push(Card {
                    needs_phone: false,
                    ..sub
                });
            }
        }
        None => {}
        // Shop and collection messages, or a carousel inside a carousel.
        Some(_) => card.needs_phone = true,
    }
    card
}

impl Card {
    fn push_button(&mut self, kind: ButtonKind, label: Option<&str>, value: Option<&str>) {
        let label = clean_line(label.unwrap_or(""), MAX_LABEL_CHARS);
        if label.is_empty() {
            self.needs_phone = true;
            return;
        }
        let (kind, value) = match kind {
            ButtonKind::Url => match value.and_then(web_url) {
                Some(url) => (ButtonKind::Url, url),
                None => (ButtonKind::Other, String::new()),
            },
            ButtonKind::Copy => {
                let code = clean_line(value.unwrap_or(""), MAX_CODE_CHARS);
                if code.is_empty() {
                    (ButtonKind::Other, String::new())
                } else {
                    (ButtonKind::Copy, code)
                }
            }
            ButtonKind::Call => match value.and_then(phone_digits) {
                Some(digits) => (ButtonKind::Call, digits),
                None => (ButtonKind::Other, String::new()),
            },
            other => (other, String::new()),
        };
        if self.buttons.len() >= MAX_BUTTONS {
            self.needs_phone = true;
            return;
        }
        self.buttons.push(Button { kind, label, value });
    }

    /// One "native flow" button. Its settings come as JSON; only the fields a known button
    /// needs are read.
    fn push_native(&mut self, name: Option<&str>, params_json: Option<&str>) {
        let params: Value = params_json
            .filter(|p| p.len() <= MAX_PARAMS_JSON_BYTES)
            .and_then(|p| serde_json::from_str(p).ok())
            .unwrap_or(Value::Null);
        let field = |key: &str| params.get(key).and_then(Value::as_str);
        let label = field("display_text").or_else(|| field("title"));
        match name.unwrap_or("") {
            "quick_reply" => self.push_button(ButtonKind::Reply, label, None),
            "cta_url" => self.push_button(ButtonKind::Url, label, field("url")),
            "cta_copy" => self.push_button(ButtonKind::Copy, label, field("copy_code")),
            "cta_call" => self.push_button(ButtonKind::Call, label, field("phone_number")),
            "single_select" if self.list.is_none() => {
                self.set_list(label, native_list_sections(&params));
            }
            _ => self.push_button(ButtonKind::Other, label, None),
        }
    }

    fn set_list(&mut self, button: Option<&str>, sections: Vec<ListSection>) {
        let mut kept: Vec<ListSection> = Vec::new();
        let mut rows_left = MAX_ROWS;
        for section in sections {
            if kept.len() >= MAX_SECTIONS || rows_left == 0 {
                self.needs_phone = true;
                break;
            }
            let total = section.rows.len();
            let rows: Vec<ListRow> = section
                .rows
                .into_iter()
                .filter(|r| !r.title.is_empty())
                .take(rows_left)
                .collect();
            if rows.len() < total {
                self.needs_phone = true;
            }
            if rows.is_empty() {
                continue;
            }
            rows_left -= rows.len();
            kept.push(ListSection {
                title: section.title,
                rows,
            });
        }
        let button = clean_line(button.unwrap_or(""), MAX_LABEL_CHARS);
        if kept.is_empty() {
            // Nothing to list: keep the button visible so the person knows it's there.
            self.push_button(ButtonKind::Other, Some(&button), None);
            self.needs_phone = true;
            return;
        }
        self.list = Some(OptionList {
            button,
            sections: kept,
        });
    }

    /// Plain text for the chat list, notifications, search and copying. The footer is left out.
    pub fn summary(&self) -> String {
        let own = join_non_empty(&[self.header.as_str(), self.body.as_str()], "\n");
        if !own.is_empty() {
            return own;
        }
        if let Some(first) = self.cards.iter().map(Card::summary).find(|s| !s.is_empty()) {
            return first;
        }
        self.buttons
            .first()
            .map(|b| b.label.clone())
            .or_else(|| self.list.as_ref().map(|l| l.button.clone()))
            .unwrap_or_default()
    }

    /// The card as the app reads it (`interactive` in a message event).
    pub fn to_json(&self) -> Value {
        let buttons: Vec<Value> = self
            .buttons
            .iter()
            .map(|b| json!({ "kind": b.kind.as_str(), "label": b.label, "value": b.value }))
            .collect();
        let mut out = json!({
            "header": self.header,
            "body": self.body,
            "footer": self.footer,
            "buttons": buttons,
            "needsPhone": self.needs_phone,
        });
        if let Some(list) = &self.list {
            let sections: Vec<Value> = list
                .sections
                .iter()
                .map(|s| {
                    let rows: Vec<Value> = s
                        .rows
                        .iter()
                        .map(|r| json!({ "title": r.title, "description": r.description }))
                        .collect();
                    json!({ "title": s.title, "rows": rows })
                })
                .collect();
            out["list"] = json!({ "button": list.button, "sections": sections });
        }
        if !self.cards.is_empty() {
            out["cards"] = Value::Array(self.cards.iter().map(Card::to_json).collect());
        }
        out
    }
}

/// The sections of a native "single_select" list: `{"sections":[{"title","rows":[{"title",
/// "description"}]}]}`. Row ids are only needed to answer, which this doesn't do.
fn native_list_sections(params: &Value) -> Vec<ListSection> {
    let text = |v: &Value, key: &str| v.get(key).and_then(Value::as_str).unwrap_or("").to_string();
    params
        .get("sections")
        .and_then(Value::as_array)
        .map(|sections| {
            sections
                .iter()
                .map(|s| ListSection {
                    title: clean_line(&text(s, "title"), MAX_LINE_CHARS),
                    rows: s
                        .get("rows")
                        .and_then(Value::as_array)
                        .map(|rows| {
                            rows.iter()
                                .map(|r| ListRow {
                                    title: clean_line(&text(r, "title"), MAX_LINE_CHARS),
                                    description: clean_line(&text(r, "description"), MAX_LINE_CHARS),
                                })
                                .collect()
                        })
                        .unwrap_or_default(),
                })
                .collect()
        })
        .unwrap_or_default()
}

/// Only plain web links (http or https, with a host and no user name or password in them).
fn web_url(raw: &str) -> Option<String> {
    let url = raw.trim();
    if url.is_empty()
        || url.chars().count() > MAX_URL_CHARS
        || url.chars().any(|c| c.is_whitespace() || c.is_control())
    {
        return None;
    }
    let lower = url.to_ascii_lowercase();
    let rest = lower
        .strip_prefix("https://")
        .or_else(|| lower.strip_prefix("http://"))?;
    let authority = rest.split(['/', '?', '#']).next().unwrap_or("");
    if authority.is_empty() || authority.contains('@') {
        return None;
    }
    Some(url.to_string())
}

/// The digits of a phone number, if it looks like one.
fn phone_digits(raw: &str) -> Option<String> {
    let digits: String = raw.chars().filter(char::is_ascii_digit).collect();
    (5..=20).contains(&digits.len()).then_some(digits)
}

/// Text with control characters removed (line breaks and tabs kept), trimmed and capped.
fn clean_text(raw: &str, max_chars: usize) -> String {
    raw.chars()
        .filter(|c| !c.is_control() || *c == '\n' || *c == '\t')
        .take(max_chars)
        .collect::<String>()
        .trim()
        .to_string()
}

/// One line of text: line breaks become spaces.
fn clean_line(raw: &str, max_chars: usize) -> String {
    raw.chars()
        .map(|c| if c == '\n' || c == '\r' || c == '\t' { ' ' } else { c })
        .filter(|c| !c.is_control())
        .take(max_chars)
        .collect::<String>()
        .trim()
        .to_string()
}

fn join_non_empty(parts: &[&str], sep: &str) -> String {
    parts
        .iter()
        .filter(|p| !p.is_empty())
        .copied()
        .collect::<Vec<_>>()
        .join(sep)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn web_links_must_be_plain_http_or_https() {
        assert_eq!(web_url(" https://shop.example/track?id=1 ").as_deref(), Some("https://shop.example/track?id=1"));
        assert_eq!(web_url("http://example.com").as_deref(), Some("http://example.com"));
        assert_eq!(web_url("javascript:alert(1)"), None);
        assert_eq!(web_url("intent://scan#Intent;end"), None);
        assert_eq!(web_url("https://user:pass@example.com/"), None);
        assert_eq!(web_url("https:///path"), None);
        assert_eq!(web_url("https://exa mple.com"), None);
    }

    #[test]
    fn phone_numbers_keep_only_digits() {
        assert_eq!(phone_digits("+1 (555) 010-2030").as_deref(), Some("15550102030"));
        assert_eq!(phone_digits("123"), None);
    }

    #[test]
    fn native_flow_buttons_read_only_known_fields() {
        let mut card = Card::default();
        card.push_native(Some("cta_copy"), Some(r#"{"display_text":"Copy code","copy_code":"482913"}"#));
        card.push_native(Some("cta_url"), Some(r#"{"display_text":"Track","url":"https://t.example/1"}"#));
        card.push_native(Some("cta_url"), Some(r#"{"display_text":"Bad","url":"file:///sdcard"}"#));
        card.push_native(Some("quick_reply"), Some(r#"{"display_text":"Yes","id":"y"}"#));
        card.push_native(Some("galaxy_message"), Some(r#"{"display_text":"Fill form","flow_token":"secret"}"#));
        card.push_native(Some("quick_reply"), Some("not json"));
        let kinds: Vec<_> = card.buttons.iter().map(|b| (b.kind, b.label.as_str(), b.value.as_str())).collect();
        assert_eq!(
            kinds,
            vec![
                (ButtonKind::Copy, "Copy code", "482913"),
                (ButtonKind::Url, "Track", "https://t.example/1"),
                (ButtonKind::Other, "Bad", ""),
                (ButtonKind::Reply, "Yes", ""),
                (ButtonKind::Other, "Fill form", ""),
            ]
        );
        // The unreadable button has no label to show.
        assert!(card.needs_phone);
        assert!(!card.to_json().to_string().contains("secret"));
    }

    #[test]
    fn native_single_select_becomes_a_list() {
        let mut card = Card::default();
        card.push_native(
            Some("single_select"),
            Some(r#"{"title":"Pick a time","sections":[{"title":"Today","rows":[{"title":"9:00","description":"Morning","id":"a"},{"title":"","id":"b"}]}]}"#),
        );
        let list = card.list.expect("list");
        assert_eq!(list.button, "Pick a time");
        assert_eq!(list.sections.len(), 1);
        assert_eq!(list.sections[0].rows, vec![ListRow { title: "9:00".into(), description: "Morning".into() }]);
    }

    #[test]
    fn legacy_buttons_message_is_read() {
        let mut m = wa::message::ButtonsMessage::default();
        m.content_text = Some("Your order shipped".into());
        m.footer_text = Some("Reply STOP to opt out".into());
        let mut b = wa::message::buttons_message::Button::default();
        let mut t = wa::message::buttons_message::button::ButtonText::default();
        t.display_text = Some("Thanks".into());
        b.button_text = whatsapp_rust::waproto::protobuf::MessageField::some(t);
        m.buttons.push(b);
        let card = from_buttons(&m);
        assert_eq!(card.body, "Your order shipped");
        assert_eq!(card.summary(), "Your order shipped");
        assert_eq!(card.buttons.len(), 1);
        assert_eq!(card.buttons[0].kind, ButtonKind::Reply);
        assert!(!card.needs_phone);
    }

    #[test]
    fn summary_falls_back_to_a_button_label() {
        let mut card = Card::default();
        card.push_button(ButtonKind::Reply, Some("Start"), None);
        assert_eq!(card.summary(), "Start");
    }
}
