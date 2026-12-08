//! What the QR code on the PC holds, and how it is written as text.

use base64::Engine;
use base64::engine::general_purpose::URL_SAFE_NO_PAD;
use serde::{Deserialize, Serialize};

const PREFIX: &str = "stackpad://pair?d=";
const VERSION: u32 = 1;

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PairingPayload {
    pub version: u32,
    pub device_id: String,
    pub device_name: String,
    /// Addresses the PC can be reached at on the local network (`1.2.3.4`).
    pub addresses: Vec<String>,
    pub port: u16,
    /// Fingerprint of the PC's certificate; the phone only talks to a server with this one.
    pub fingerprint: String,
    pub token: String,
    /// When the token stops working, on the PC's clock.
    pub expires_at: i64,
}

impl PairingPayload {
    pub fn new(
        device_id: String,
        device_name: String,
        addresses: Vec<String>,
        port: u16,
        fingerprint: String,
        token: String,
        expires_at: i64,
    ) -> Self {
        PairingPayload {
            version: VERSION,
            device_id,
            device_name,
            addresses,
            port,
            fingerprint,
            token,
            expires_at,
        }
    }

    /// The text put in the QR code.
    pub fn to_qr_text(&self) -> String {
        let json = serde_json::to_vec(self).expect("a payload always serializes");
        format!("{PREFIX}{}", URL_SAFE_NO_PAD.encode(json))
    }

    /// `None` when the text is not a Stackpad pairing code or is from a newer version.
    pub fn from_qr_text(text: &str) -> Option<Self> {
        let encoded = text.trim().strip_prefix(PREFIX)?;
        let json = URL_SAFE_NO_PAD.decode(encoded).ok()?;
        let payload: PairingPayload = serde_json::from_slice(&json).ok()?;
        (payload.version == VERSION).then_some(payload)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sample() -> PairingPayload {
        PairingPayload::new(
            "dev".into(),
            "My PC".into(),
            vec!["192.168.1.5".into()],
            48500,
            "ab".repeat(32),
            "cd".repeat(16),
            99,
        )
    }

    #[test]
    fn qr_text_round_trips() {
        let text = sample().to_qr_text();
        assert!(text.starts_with("stackpad://pair?d="));
        assert_eq!(PairingPayload::from_qr_text(&text), Some(sample()));
        assert_eq!(
            PairingPayload::from_qr_text(&format!("  {text}\n")),
            Some(sample())
        );
    }

    #[test]
    fn other_text_is_not_a_pairing_code() {
        assert_eq!(PairingPayload::from_qr_text("https://example.com"), None);
        assert_eq!(PairingPayload::from_qr_text("stackpad://pair?d=@@@"), None);
    }

    #[test]
    fn a_newer_version_is_refused() {
        let mut payload = sample();
        payload.version = 2;
        let json = serde_json::to_vec(&payload).unwrap();
        let text = format!("{PREFIX}{}", URL_SAFE_NO_PAD.encode(json));
        assert_eq!(PairingPayload::from_qr_text(&text), None);
    }
}
