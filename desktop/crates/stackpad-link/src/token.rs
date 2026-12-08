//! The one-time code in the pairing QR.

/// How long a pairing code works.
pub const TOKEN_LIFETIME_MS: i64 = 2 * 60 * 1000;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct PairingToken {
    value: String,
    expires_at: i64,
    used: bool,
}

impl PairingToken {
    /// A token from 16 random bytes, valid for [`TOKEN_LIFETIME_MS`] from `now`.
    pub fn new(random: [u8; 16], now: i64) -> Self {
        let value = random.iter().map(|byte| format!("{byte:02x}")).collect();
        PairingToken {
            value,
            expires_at: now + TOKEN_LIFETIME_MS,
            used: false,
        }
    }

    pub fn value(&self) -> &str {
        &self.value
    }

    pub fn expires_at(&self) -> i64 {
        self.expires_at
    }

    /// True once, when `offered` is this token and it has not expired. After that it is spent.
    pub fn consume(&mut self, offered: &str, now: i64) -> bool {
        if self.used || now > self.expires_at || !same_text(&self.value, offered) {
            return false;
        }
        self.used = true;
        true
    }
}

/// Compares without stopping at the first difference.
fn same_text(a: &str, b: &str) -> bool {
    let (a, b) = (a.as_bytes(), b.as_bytes());
    let mut difference = (a.len() != b.len()) as u8;
    for (x, y) in a.iter().zip(b) {
        difference |= x ^ y;
    }
    difference == 0
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn token_is_hex_of_the_bytes() {
        let token = PairingToken::new([0xab; 16], 0);
        assert_eq!(token.value(), "ab".repeat(16));
    }

    #[test]
    fn works_once() {
        let mut token = PairingToken::new([1; 16], 1000);
        let value = token.value().to_string();
        assert!(token.consume(&value, 1500));
        assert!(!token.consume(&value, 1500));
    }

    #[test]
    fn wrong_code_does_not_spend_it() {
        let mut token = PairingToken::new([1; 16], 0);
        let value = token.value().to_string();
        assert!(!token.consume("nope", 10));
        assert!(!token.consume(&value[..31], 10));
        assert!(token.consume(&value, 10));
    }

    #[test]
    fn expires() {
        let mut token = PairingToken::new([1; 16], 0);
        let value = token.value().to_string();
        assert!(!token.consume(&value, TOKEN_LIFETIME_MS + 1));
        assert!(token.consume(&value, TOKEN_LIFETIME_MS));
    }
}
