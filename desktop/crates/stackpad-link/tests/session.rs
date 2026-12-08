//! Pairing and syncing two devices over a real TLS connection on the loopback address.

use std::net::{SocketAddr, TcpListener};
use std::thread::{self, JoinHandle};

use stackpad_core::Note;
use stackpad_core::block::{Block, ImageBlock, TextBlock, TextLevel, TextSize};
use stackpad_link::tls;
use stackpad_link::{
    Identity, InitiatorOptions, LinkError, MemoryMedia, Outcome, PairingToken, PeerBook,
    run_initiator, serve,
};
use stackpad_store::Store;

const NOW: i64 = 1_000_000_000_000;

fn note(id: &str, title: &str, image: Option<&str>) -> Note {
    let mut blocks = vec![Block::Text(TextBlock {
        id: "b".into(),
        level: TextLevel::Paragraph,
        text: title.into(),
        spans: Vec::new(),
        size: TextSize::Normal,
    })];
    if let Some(name) = image {
        blocks.push(Block::Image(ImageBlock {
            id: "i".into(),
            file_name: name.into(),
            caption: String::new(),
            original_file_name: None,
        }));
    }
    Note {
        id: id.into(),
        title: title.into(),
        blocks,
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

struct Server {
    address: SocketAddr,
    handle: JoinHandle<(Result<Outcome, LinkError>, Store, MemoryMedia, PeerBook)>,
}

/// Serves exactly one connection.
fn start_server(
    identity: Identity,
    store: Store,
    media: MemoryMedia,
    peers: PeerBook,
    mut token: Option<PairingToken>,
) -> Server {
    let listener = TcpListener::bind("127.0.0.1:0").unwrap();
    let address = listener.local_addr().unwrap();
    let handle = thread::spawn(move || {
        let (mut store, mut media, mut peers) = (store, media, peers);
        let config = tls::server_config(&identity).unwrap();
        let (tcp, _) = listener.accept().unwrap();
        let result = tls::accept(tcp, config).and_then(|(mut stream, fingerprint)| {
            serve(
                &mut stream,
                &mut store,
                &mut media,
                &identity,
                &fingerprint,
                &mut peers,
                token.as_mut(),
                &|| NOW,
            )
        });
        (result, store, media, peers)
    });
    Server { address, handle }
}

fn run_client(
    server: &Server,
    identity: &Identity,
    server_fingerprint: &str,
    store: &mut Store,
    media: &mut MemoryMedia,
    options: &InitiatorOptions<'_>,
) -> Result<Outcome, LinkError> {
    let config = tls::client_config(identity, server_fingerprint)?;
    let mut stream = tls::connect(server.address, config)?;
    run_initiator(&mut stream, store, media, identity, options, &|| NOW)
}

#[test]
fn pairing_then_syncing_notes_and_pictures_both_ways() {
    let pc = Identity::generate("PC").unwrap();
    let phone = Identity::generate("Phone").unwrap();

    let mut pc_store = Store::open_in_memory().unwrap();
    let mut pc_media = MemoryMedia::default();
    pc_store
        .save_note(&note("from-pc", "pc note", Some("pc.jpg")), 10)
        .unwrap();
    pc_media.files.insert("pc.jpg".into(), vec![1, 2, 3]);

    let mut phone_store = Store::open_in_memory().unwrap();
    let mut phone_media = MemoryMedia::default();
    phone_store
        .save_note(&note("from-phone", "phone note", Some("phone.jpg")), 11)
        .unwrap();
    phone_media.files.insert("phone.jpg".into(), vec![9, 8]);

    let token = PairingToken::new([7; 16], NOW);
    let code = token.value().to_string();
    let server = start_server(
        pc.clone(),
        pc_store,
        pc_media,
        PeerBook::default(),
        Some(token),
    );
    let outcome = run_client(
        &server,
        &phone,
        &pc.fingerprint(),
        &mut phone_store,
        &mut phone_media,
        &InitiatorOptions {
            pairing_token: Some(&code),
            expect_peer: Some(&pc.device_id),
            last_sync_at: None,
        },
    )
    .unwrap();
    let (server_result, pc_store, pc_media, peers) = server.handle.join().unwrap();
    server_result.unwrap();

    assert_eq!(outcome.peer_device_id, pc.device_id);
    assert!(pc_store.note("from-phone").unwrap().is_some());
    assert!(phone_store.note("from-pc").unwrap().is_some());
    assert_eq!(pc_media.files["phone.jpg"], vec![9, 8]);
    assert_eq!(phone_media.files["pc.jpg"], vec![1, 2, 3]);
    assert_eq!(peers.peers().len(), 1);
    assert_eq!(peers.peers()[0].device_id, phone.device_id);
    assert_eq!(peers.peers()[0].fingerprint, phone.fingerprint());
}

#[test]
fn a_remembered_device_syncs_again_without_a_code_and_deletions_travel() {
    let pc = Identity::generate("PC").unwrap();
    let phone = Identity::generate("Phone").unwrap();
    let mut pc_store = Store::open_in_memory().unwrap();
    let mut phone_store = Store::open_in_memory().unwrap();
    pc_store.save_note(&note("n", "shared", None), 10).unwrap();
    let mut peers = PeerBook::default();
    peers.add(stackpad_link::PairedPeer {
        device_id: phone.device_id.clone(),
        name: "Phone".into(),
        fingerprint: phone.fingerprint(),
        paired_at: 1,
        last_sync_at: None,
    });

    let server = start_server(
        pc.clone(),
        pc_store,
        MemoryMedia::default(),
        peers.clone(),
        None,
    );
    let mut phone_media = MemoryMedia::default();
    run_client(
        &server,
        &phone,
        &pc.fingerprint(),
        &mut phone_store,
        &mut phone_media,
        &InitiatorOptions {
            pairing_token: None,
            expect_peer: Some(&pc.device_id),
            last_sync_at: None,
        },
    )
    .unwrap();
    let (result, mut pc_store, _, _) = server.handle.join().unwrap();
    result.unwrap();
    assert!(phone_store.note("n").unwrap().is_some());

    // The phone deletes the note for good; the next sync removes it on the PC.
    phone_store.delete_forever("n", NOW - 500).unwrap();
    let server = start_server(pc.clone(), pc_store, MemoryMedia::default(), peers, None);
    let outcome = run_client(
        &server,
        &phone,
        &pc.fingerprint(),
        &mut phone_store,
        &mut phone_media,
        &InitiatorOptions {
            pairing_token: None,
            expect_peer: Some(&pc.device_id),
            last_sync_at: Some(NOW - 1000),
        },
    )
    .unwrap();
    let (result, pc_store, _, _) = server.handle.join().unwrap();
    result.unwrap();
    assert!(pc_store.note("n").unwrap().is_none());
    assert_eq!(outcome.sent, 0);
}

#[test]
fn a_wrong_or_missing_code_is_refused_and_nothing_is_paired() {
    let pc = Identity::generate("PC").unwrap();
    let phone = Identity::generate("Phone").unwrap();
    let token = PairingToken::new([7; 16], NOW);
    let server = start_server(
        pc.clone(),
        Store::open_in_memory().unwrap(),
        MemoryMedia::default(),
        PeerBook::default(),
        Some(token),
    );
    let mut store = Store::open_in_memory().unwrap();
    let error = run_client(
        &server,
        &phone,
        &pc.fingerprint(),
        &mut store,
        &mut MemoryMedia::default(),
        &InitiatorOptions {
            pairing_token: Some("not-the-code"),
            expect_peer: None,
            last_sync_at: None,
        },
    )
    .unwrap_err();
    assert!(matches!(error, LinkError::Peer(_)), "{error}");
    let (result, _, _, peers) = server.handle.join().unwrap();
    assert!(result.is_err());
    assert!(peers.peers().is_empty());
}

#[test]
fn an_unknown_device_without_a_code_is_refused() {
    let pc = Identity::generate("PC").unwrap();
    let stranger = Identity::generate("Stranger").unwrap();
    let server = start_server(
        pc.clone(),
        Store::open_in_memory().unwrap(),
        MemoryMedia::default(),
        PeerBook::default(),
        None,
    );
    let error = run_client(
        &server,
        &stranger,
        &pc.fingerprint(),
        &mut Store::open_in_memory().unwrap(),
        &mut MemoryMedia::default(),
        &InitiatorOptions {
            pairing_token: None,
            expect_peer: None,
            last_sync_at: None,
        },
    )
    .unwrap_err();
    assert!(matches!(error, LinkError::Peer(_)), "{error}");
    server.handle.join().unwrap().0.unwrap_err();
}

#[test]
fn a_server_with_another_certificate_is_not_trusted() {
    let pc = Identity::generate("PC").unwrap();
    let impostor = Identity::generate("PC").unwrap();
    let phone = Identity::generate("Phone").unwrap();
    let server = start_server(
        impostor,
        Store::open_in_memory().unwrap(),
        MemoryMedia::default(),
        PeerBook::default(),
        None,
    );
    let error = run_client(
        &server,
        &phone,
        &pc.fingerprint(),
        &mut Store::open_in_memory().unwrap(),
        &mut MemoryMedia::default(),
        &InitiatorOptions {
            pairing_token: None,
            expect_peer: None,
            last_sync_at: None,
        },
    )
    .unwrap_err();
    assert!(matches!(error, LinkError::Tls(_)), "{error}");
    let _ = server.handle.join();
}

#[test]
fn an_identity_is_kept_between_runs() {
    let dir = std::env::temp_dir().join(format!("stackpad-id-{}", std::process::id()));
    let first = Identity::load_or_create(&dir, "PC").unwrap();
    let second = Identity::load_or_create(&dir, "PC").unwrap();
    assert_eq!(first.device_id, second.device_id);
    assert_eq!(first.fingerprint(), second.fingerprint());
    std::fs::remove_dir_all(&dir).unwrap();
}
