//! The PC listener with a phone-like client: pairing from the offered code, then a plain sync.

use std::net::{Ipv4Addr, SocketAddr};
use std::path::PathBuf;
use std::sync::mpsc::channel;
use std::sync::{Arc, Mutex};
use std::time::Duration;

use stackpad_core::Note;
use stackpad_core::block::{Block, TextBlock, TextLevel, TextSize};
use stackpad_link::tls;
use stackpad_link::{
    Identity, InitiatorOptions, MemoryMedia, PeerBook, SyncEvent, SyncHost, qr, run_initiator,
};
use stackpad_store::Store;

fn note(id: &str, title: &str) -> Note {
    Note {
        id: id.into(),
        title: title.into(),
        blocks: vec![Block::Text(TextBlock {
            id: "b".into(),
            level: TextLevel::Paragraph,
            text: title.into(),
            spans: Vec::new(),
            size: TextSize::Normal,
        })],
        pinned: false,
        created_at: 1,
        updated_at: 1,
        folder_id: None,
        tags: Vec::new(),
        color: 0,
        trashed_at: None,
        locked: false,
        archived: false,
    }
}

fn temp_file(name: &str) -> PathBuf {
    let dir = std::env::temp_dir().join(format!("stackpad-listener-{}", std::process::id()));
    std::fs::create_dir_all(&dir).unwrap();
    dir.join(name)
}

#[test]
fn a_phone_pairs_with_the_offered_code_and_syncs_again_later() {
    let pc = Identity::generate("PC").unwrap();
    let phone = Identity::generate("Phone").unwrap();
    let mut pc_store = Store::open_in_memory().unwrap();
    pc_store.save_note(&note("pc-note", "from pc"), 10).unwrap();
    let store = Arc::new(Mutex::new(pc_store));
    let peers_path = temp_file("peers.json");
    let host = Arc::new(SyncHost::new(
        pc.clone(),
        store.clone(),
        Box::new(MemoryMedia::default()),
        PeerBook::default(),
        peers_path.clone(),
    ));
    let (events, inbox) = channel();
    let listener = host.listen(0, events).unwrap();
    let offer = host.new_pairing_offer(listener.port());
    assert_eq!(offer.fingerprint, pc.fingerprint());
    assert!(qr::render(&offer.to_qr_text()).is_ok());

    let address = SocketAddr::from((Ipv4Addr::LOCALHOST, listener.port()));
    let mut phone_store = Store::open_in_memory().unwrap();
    phone_store
        .save_note(&note("phone-note", "from phone"), 11)
        .unwrap();
    let mut media = MemoryMedia::default();
    let config = tls::client_config(&phone, &offer.fingerprint).unwrap();
    let mut stream = tls::connect(address, config).unwrap();
    run_initiator(
        &mut stream,
        &mut phone_store,
        &mut media,
        &phone,
        &InitiatorOptions {
            pairing_token: Some(&offer.token),
            expect_peer: Some(&offer.device_id),
            last_sync_at: None,
        },
        &|| {
            std::time::SystemTime::now()
                .duration_since(std::time::UNIX_EPOCH)
                .unwrap()
                .as_millis() as i64
        },
    )
    .unwrap();
    assert!(matches!(
        inbox.recv_timeout(Duration::from_secs(10)).unwrap(),
        SyncEvent::Paired(name) if name == "Phone"
    ));
    assert!(phone_store.note("pc-note").unwrap().is_some());
    assert!(store.lock().unwrap().note("phone-note").unwrap().is_some());
    assert_eq!(PeerBook::load(&peers_path).unwrap().peers().len(), 1);

    // The code is spent: a second pairing with it fails, but the remembered phone syncs freely.
    let config = tls::client_config(&phone, &offer.fingerprint).unwrap();
    let mut stream = tls::connect(address, config).unwrap();
    run_initiator(
        &mut stream,
        &mut phone_store,
        &mut media,
        &phone,
        &InitiatorOptions {
            pairing_token: None,
            expect_peer: Some(&offer.device_id),
            last_sync_at: Some(0),
        },
        &|| {
            std::time::SystemTime::now()
                .duration_since(std::time::UNIX_EPOCH)
                .unwrap()
                .as_millis() as i64
        },
    )
    .unwrap();
    assert!(matches!(
        inbox.recv_timeout(Duration::from_secs(10)).unwrap(),
        SyncEvent::Synced(_)
    ));
    listener.stop();
    let _ = std::fs::remove_file(peers_path);
}
