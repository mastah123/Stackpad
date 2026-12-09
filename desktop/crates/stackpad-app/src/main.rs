#![cfg_attr(all(windows, not(debug_assertions)), windows_subsystem = "windows")]
//! Stackpad for desktop. This version reads notes and syncs with the phone; editing comes later.

mod format;
mod lines;
mod paths;
mod qr_image;

use std::cell::Cell;
use std::error::Error;
use std::rc::Rc;
use std::sync::mpsc::channel;
use std::sync::{Arc, Mutex, MutexGuard};
use std::time::{Duration, SystemTime, UNIX_EPOCH};

use slint::{ModelRc, SharedString, Timer, TimerMode, VecModel, Weak};
use stackpad_core::NoteSummary;
use stackpad_link::{DirMedia, Identity, PeerBook, SyncEvent, SyncHost, qr};
use stackpad_store::Store;

slint::include_modules!();

const PREFERRED_PORT: u16 = 48500;

fn now_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

fn locked<T>(mutex: &Mutex<T>) -> MutexGuard<'_, T> {
    mutex
        .lock()
        .unwrap_or_else(|poisoned| poisoned.into_inner())
}

fn row(summary: &NoteSummary) -> NoteRow {
    NoteRow {
        id: summary.id.clone().into(),
        title: summary.title.clone().into(),
        preview: if summary.locked {
            "Locked note".into()
        } else {
            summary.preview.replace('\n', " ").into()
        },
        date: format::date(summary.updated_at).into(),
        pinned: summary.pinned,
    }
}

/// Fills the list of notes from the current tab and search text.
fn refresh_notes(ui: &AppWindow, store: &Mutex<Store>) {
    let query = ui.get_query();
    let store = locked(store);
    let found = if query.trim().is_empty() {
        match ui.get_view() {
            1 => store.archived_notes(),
            2 => store.trashed_notes(),
            _ => store.active_notes(),
        }
    } else {
        store.search(query.trim())
    };
    let rows: Vec<NoteRow> = found.unwrap_or_default().iter().map(row).collect();
    ui.set_notes(ModelRc::new(VecModel::from(rows)));
}

/// Shows the note with this id (or clears the reading view).
fn show_note(ui: &AppWindow, store: &Mutex<Store>, id: &str) {
    let note = locked(store).note(id).ok().flatten();
    match note {
        Some(note) => {
            let shown: Vec<Line> = lines::lines(&note)
                .into_iter()
                .map(|l| Line {
                    kind: l.kind as i32,
                    text: l.text.into(),
                    indent: i32::from(l.indent),
                })
                .collect();
            ui.set_lines(ModelRc::new(VecModel::from(shown)));
            ui.set_note_title(note.title.clone().into());
            let mut meta = format!("Edited {}", format::date(note.updated_at));
            if !note.tags.is_empty() {
                meta.push_str(&format!("  ·  {}", note.tags.join(", ")));
            }
            ui.set_note_meta(meta.into());
            ui.set_selected_id(id.into());
            ui.set_has_note(true);
        }
        None => {
            ui.set_selected_id(SharedString::new());
            ui.set_has_note(false);
        }
    }
}

fn refresh_paired(ui: &AppWindow, peers: &Mutex<PeerBook>) {
    let rows: Vec<PairedRow> = locked(peers)
        .peers()
        .iter()
        .map(|peer| PairedRow {
            id: peer.device_id.clone().into(),
            name: peer.name.clone().into(),
            last: match peer.last_sync_at {
                Some(at) => format!("Last synced {}", format::date(at)),
                None => "Not synced yet".to_string(),
            }
            .into(),
        })
        .collect();
    ui.set_paired(ModelRc::new(VecModel::from(rows)));
}

fn main() -> Result<(), Box<dyn Error>> {
    let dir = paths::data_dir();
    std::fs::create_dir_all(&dir)?;
    let mut opened = Store::open(&dir.join("stackpad.db"))?;
    let now = now_ms();
    let _ = opened.purge_expired_trash(now);
    let _ = opened.purge_tombstones(now);
    let store = Arc::new(Mutex::new(opened));

    let env = |key: &str| std::env::var(key).ok();
    let identity = Identity::load_or_create(&dir.join("identity"), &paths::device_name(&env))?;
    let peers_path = dir.join("peers.json");
    let host = Arc::new(SyncHost::new(
        identity,
        store.clone(),
        Box::new(DirMedia::new(dir.join("media"))),
        PeerBook::load(&peers_path)?,
        peers_path,
    ));

    let (events, inbox) = channel();
    let listener = host
        .listen(PREFERRED_PORT, events.clone())
        .or_else(|_| host.listen(0, events))?;
    let port = listener.port();

    let ui = AppWindow::new()?;
    refresh_notes(&ui, &store);
    refresh_paired(&ui, &host.peers);
    ui.set_status(format!("Listening on port {port}.").into());

    ui.on_search({
        let (weak, store): (Weak<AppWindow>, _) = (ui.as_weak(), store.clone());
        move |_| {
            if let Some(ui) = weak.upgrade() {
                refresh_notes(&ui, &store);
            }
        }
    });
    ui.on_switch_view({
        let (weak, store) = (ui.as_weak(), store.clone());
        move |view| {
            if let Some(ui) = weak.upgrade() {
                ui.set_view(view);
                ui.set_query(SharedString::new());
                show_note(&ui, &store, "");
                refresh_notes(&ui, &store);
            }
        }
    });
    ui.on_select_note({
        let (weak, store) = (ui.as_weak(), store.clone());
        move |id| {
            if let Some(ui) = weak.upgrade() {
                ui.set_sync_open(false);
                show_note(&ui, &store, &id);
            }
        }
    });
    ui.on_toggle_sync({
        let weak = ui.as_weak();
        move || {
            if let Some(ui) = weak.upgrade() {
                ui.set_sync_open(!ui.get_sync_open());
            }
        }
    });

    // The pairing code stops working after two minutes; the timer below hides it then.
    let code_expires = Rc::new(Cell::new(0i64));
    ui.on_show_pairing({
        let (weak, host, expires) = (ui.as_weak(), host.clone(), code_expires.clone());
        move || {
            let Some(ui) = weak.upgrade() else { return };
            let offer = host.new_pairing_offer(port);
            if offer.addresses.is_empty() {
                ui.set_pairing_active(false);
                ui.set_pairing_hint("This computer is not connected to a network.".into());
                return;
            }
            match qr::render(&offer.to_qr_text()) {
                Ok(matrix) => {
                    ui.set_qr(qr_image::image(&matrix));
                    ui.set_pairing_active(true);
                    ui.set_pairing_hint(
                        format!(
                            "Scan within 2 minutes. This computer: {}.",
                            offer.addresses.join(", ")
                        )
                        .into(),
                    );
                    expires.set(offer.expires_at);
                }
                Err(error) => {
                    ui.set_pairing_active(false);
                    ui.set_pairing_hint(format!("Could not make the code: {error}").into());
                }
            }
        }
    });
    ui.on_stop_pairing({
        let (weak, host) = (ui.as_weak(), host.clone());
        move || {
            host.cancel_pairing_offer();
            if let Some(ui) = weak.upgrade() {
                ui.set_pairing_active(false);
                ui.set_pairing_hint(SharedString::new());
            }
        }
    });
    ui.on_forget({
        let (weak, host) = (ui.as_weak(), host.clone());
        move |id| {
            {
                let mut peers = locked(&host.peers);
                peers.remove(&id);
                let _ = peers.save(&host.peers_path);
            }
            if let Some(ui) = weak.upgrade() {
                refresh_paired(&ui, &host.peers);
                ui.set_status("Phone forgotten. Notes are unchanged.".into());
            }
        }
    });

    // Every half second: report finished syncs and hide an expired pairing code.
    let timer = Timer::default();
    timer.start(TimerMode::Repeated, Duration::from_millis(500), {
        let (weak, store, host) = (ui.as_weak(), store.clone(), host.clone());
        move || {
            let Some(ui) = weak.upgrade() else { return };
            for event in inbox.try_iter() {
                match event {
                    SyncEvent::Paired(name) => {
                        ui.set_pairing_active(false);
                        ui.set_pairing_hint(SharedString::new());
                        ui.set_status(format!("Paired with {name}.").into());
                    }
                    SyncEvent::Synced(outcome) => ui.set_status(
                        format!(
                            "Synced with {}: {} received, {} sent, {} deleted here.",
                            outcome.peer_name, outcome.received, outcome.sent, outcome.deleted_here
                        )
                        .into(),
                    ),
                    SyncEvent::Failed(reason) => {
                        ui.set_status(format!("Sync failed: {reason}").into())
                    }
                }
                refresh_notes(&ui, &store);
                refresh_paired(&ui, &host.peers);
                let selected = ui.get_selected_id();
                if !selected.is_empty() {
                    show_note(&ui, &store, &selected);
                }
            }
            if ui.get_pairing_active() && now_ms() > code_expires.get() {
                host.cancel_pairing_offer();
                ui.set_pairing_active(false);
                ui.set_pairing_hint("The code expired. Show a new one.".into());
            }
        }
    });

    ui.run()?;
    listener.stop();
    Ok(())
}
