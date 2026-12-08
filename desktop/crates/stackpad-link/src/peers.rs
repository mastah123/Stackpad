//! Devices this one has paired with.

use std::fs;
use std::path::Path;

use serde::{Deserialize, Serialize};

use crate::error::Result;

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct PairedPeer {
    pub device_id: String,
    pub name: String,
    pub fingerprint: String,
    pub paired_at: i64,
    /// When the last sync with it finished, on our clock.
    #[serde(default)]
    pub last_sync_at: Option<i64>,
}

#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
pub struct PeerBook {
    peers: Vec<PairedPeer>,
}

impl PeerBook {
    pub fn peers(&self) -> &[PairedPeer] {
        &self.peers
    }

    pub fn find_by_id(&self, device_id: &str) -> Option<&PairedPeer> {
        self.peers.iter().find(|p| p.device_id == device_id)
    }

    pub fn find_by_fingerprint(&self, fingerprint: &str) -> Option<&PairedPeer> {
        self.peers.iter().find(|p| p.fingerprint == fingerprint)
    }

    /// Adds the peer, replacing an earlier pairing with the same device id.
    pub fn add(&mut self, peer: PairedPeer) {
        self.peers.retain(|p| p.device_id != peer.device_id);
        self.peers.push(peer);
    }

    pub fn remove(&mut self, device_id: &str) {
        self.peers.retain(|p| p.device_id != device_id);
    }

    pub fn set_last_sync(&mut self, device_id: &str, at: i64) {
        if let Some(peer) = self.peers.iter_mut().find(|p| p.device_id == device_id) {
            peer.last_sync_at = Some(at);
        }
    }

    /// The saved list, or an empty one when there is no file yet.
    pub fn load(path: &Path) -> Result<PeerBook> {
        match fs::read(path) {
            Ok(bytes) => Ok(serde_json::from_slice(&bytes)?),
            Err(e) if e.kind() == std::io::ErrorKind::NotFound => Ok(PeerBook::default()),
            Err(e) => Err(e.into()),
        }
    }

    pub fn save(&self, path: &Path) -> Result<()> {
        fs::write(path, serde_json::to_vec_pretty(self)?)?;
        Ok(())
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn peer(id: &str, fingerprint: &str) -> PairedPeer {
        PairedPeer {
            device_id: id.into(),
            name: "Phone".into(),
            fingerprint: fingerprint.into(),
            paired_at: 1,
            last_sync_at: None,
        }
    }

    #[test]
    fn add_find_replace_remove() {
        let mut book = PeerBook::default();
        book.add(peer("a", "f1"));
        book.add(peer("b", "f2"));
        book.add(peer("a", "f3"));
        assert_eq!(book.peers().len(), 2);
        assert!(book.find_by_fingerprint("f1").is_none());
        assert_eq!(book.find_by_fingerprint("f3").unwrap().device_id, "a");
        book.set_last_sync("b", 50);
        assert_eq!(book.find_by_id("b").unwrap().last_sync_at, Some(50));
        book.remove("a");
        assert!(book.find_by_id("a").is_none());
    }

    #[test]
    fn saved_and_loaded_again() {
        let dir = std::env::temp_dir().join(format!("stackpad-peers-{}", std::process::id()));
        std::fs::create_dir_all(&dir).unwrap();
        let path = dir.join("peers.json");
        assert_eq!(PeerBook::load(&path).unwrap(), PeerBook::default());
        let mut book = PeerBook::default();
        book.add(peer("a", "f1"));
        book.save(&path).unwrap();
        assert_eq!(PeerBook::load(&path).unwrap(), book);
        std::fs::remove_dir_all(&dir).unwrap();
    }
}
