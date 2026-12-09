//! Finding this computer's address on the local network.

use std::net::{IpAddr, Ipv4Addr, UdpSocket};

/// The addresses a phone on the same network can try, best first. Empty when the computer is
/// not on a network.
pub fn local_addresses() -> Vec<String> {
    primary_ipv4()
        .into_iter()
        .map(|ip| ip.to_string())
        .collect()
}

/// The address used to reach the local network. A UDP "connection" only asks the system which
/// interface it would use; nothing is sent.
fn primary_ipv4() -> Option<Ipv4Addr> {
    let socket = UdpSocket::bind("0.0.0.0:0").ok()?;
    socket.connect("192.0.2.1:9").ok()?;
    match socket.local_addr().ok()?.ip() {
        IpAddr::V4(ip) if !ip.is_loopback() && !ip.is_unspecified() => Some(ip),
        _ => None,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn addresses_are_plain_ipv4_text_and_never_loopback() {
        for text in local_addresses() {
            let ip: Ipv4Addr = text.parse().unwrap();
            assert!(!ip.is_loopback() && !ip.is_unspecified());
        }
    }
}
