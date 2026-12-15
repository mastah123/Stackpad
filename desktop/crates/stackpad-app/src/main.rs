#![cfg_attr(all(windows, not(debug_assertions)), windows_subsystem = "windows")]
//! Stackpad for desktop: read and edit notes, and sync with the phone.

mod editor;
mod format;
mod menu;
mod paths;
mod qr_image;
mod settings;
mod workspace;

use std::cell::{Cell, RefCell};
use std::error::Error;
use std::rc::Rc;
use std::sync::mpsc::channel;
use std::sync::{Arc, Mutex};
use std::time::{Duration, SystemTime, UNIX_EPOCH};

use settings::Settings;
use slint::{ModelRc, SharedString, Timer, TimerMode, VecModel};
use stackpad_core::{Folder, Note, NoteSummary};
use stackpad_link::random::device_id as new_id;
use stackpad_link::{DirMedia, Identity, PeerBook, SyncEvent, SyncHost, qr};
use stackpad_store::Store;
use workspace::{Flush, Workspace, locked};

slint::include_modules!();

const PREFERRED_PORT: u16 = 48500;

fn now_ms() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}

fn row(summary: &NoteSummary) -> NoteRow {
    NoteRow {
        color: summary.color,
        tags: summary
            .tags
            .iter()
            .map(|t| format!("#{t}"))
            .collect::<Vec<_>>()
            .join(" ")
            .into(),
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

/// Everything the window callbacks share.
#[derive(Clone)]
pub(crate) struct Ctx {
    pub(crate) store: Arc<Mutex<Store>>,
    pub(crate) ws: Rc<RefCell<Workspace>>,
    pub(crate) folders: Rc<RefCell<Vec<Folder>>>,
}

impl Ctx {
    pub(crate) fn refresh_folders(&self, ui: &AppWindow) {
        let list = locked(&self.store).folders().unwrap_or_default();
        let names = |first: &[&str]| {
            let all: Vec<SharedString> = first
                .iter()
                .map(|s| SharedString::from(*s))
                .chain(list.iter().map(|f| SharedString::from(f.name.as_str())))
                .collect();
            ModelRc::new(VecModel::from(all))
        };
        ui.set_folder_names(names(&["No folder"]));
        ui.set_filter_names(names(&["All notes", "No folder"]));
        *self.folders.borrow_mut() = list;
    }

    /// Fills the list of notes from the current tab, filter and search text.
    pub(crate) fn refresh_notes(&self, ui: &AppWindow) {
        let query = ui.get_query();
        let found = {
            let store = locked(&self.store);
            if query.trim().is_empty() {
                match ui.get_view() {
                    1 => store.archived_notes(),
                    2 => store.trashed_notes(),
                    3 => store
                        .active_notes()
                        .map(|all| all.into_iter().filter(|s| s.pinned).collect()),
                    _ => store.active_notes(),
                }
            } else {
                store.search(query.trim())
            }
        };
        let folders = self.folders.borrow();
        let filter = ui.get_filter_index();
        let tag = ui.get_tag_filter();
        let tagged = |summary: &NoteSummary| {
            tag.is_empty() || summary.tags.iter().any(|t| t == tag.as_str())
        };
        let in_folder = |summary: &NoteSummary| match filter {
            0 => true,
            1 => summary.folder_id.is_none(),
            n => folders
                .get((n - 2) as usize)
                .is_some_and(|f| summary.folder_id.as_deref() == Some(f.id.as_str())),
        };
        let rows: Vec<NoteRow> = found
            .unwrap_or_default()
            .iter()
            .filter(|s| tagged(s) && in_folder(s))
            .map(row)
            .collect();
        ui.set_notes(ModelRc::new(VecModel::from(rows)));
        self.refresh_counts(ui);
    }

    /// Numbers and tag list shown in the navigation.
    pub(crate) fn refresh_counts(&self, ui: &AppWindow) {
        let store = locked(&self.store);
        let active = store.active_notes().unwrap_or_default();
        ui.set_count_all(active.len() as i32);
        ui.set_count_pinned(active.iter().filter(|s| s.pinned).count() as i32);
        ui.set_count_archive(store.archived_notes().map_or(0, |v| v.len()) as i32);
        ui.set_count_trash(store.trashed_notes().map_or(0, |v| v.len()) as i32);
        let tags: Vec<TagRow> = store
            .tag_counts()
            .unwrap_or_default()
            .into_iter()
            .map(|t| TagRow {
                tag: t.tag.into(),
                count: t.count as i32,
            })
            .collect();
        ui.set_tag_rows(ModelRc::new(VecModel::from(tags)));
    }

    pub(crate) fn show_rows(&self, ui: &AppWindow) {
        let ws = self.ws.borrow();
        let rows: Vec<EditRow> = ws
            .note()
            .map(editor::rows)
            .unwrap_or_default()
            .into_iter()
            .map(|r| EditRow {
                kind: r.kind as i32,
                block: r.block as i32,
                item: r.item,
                text: r.text.into(),
                checked: r.checked,
                indent: i32::from(r.indent),
                marker: r.marker.into(),
                first: r.first,
            })
            .collect();
        ui.set_rows(ModelRc::new(VecModel::from(rows)));
    }

    /// Shows the open note (or the empty state) completely.
    pub(crate) fn show_note(&self, ui: &AppWindow) {
        ui.set_confirm_delete(false);
        ui.set_history_open(false);
        {
            let ws = self.ws.borrow();
            match ws.note() {
                Some(note) => {
                    ui.set_has_note(true);
                    ui.set_editable(ws.editable());
                    ui.set_note_title(note.title.clone().into());
                    ui.set_note_tags(note.tags.join(", ").into());
                    ui.set_pinned(note.pinned);
                    ui.set_note_color(note.color);
                    ui.set_note_locked(note.locked);
                    ui.set_archived(note.archived);
                    ui.set_trashed(note.is_trashed());
                    ui.set_selected_id(note.id.clone().into());
                    let folder = note
                        .folder_id
                        .as_ref()
                        .and_then(|id| self.folders.borrow().iter().position(|f| &f.id == id));
                    ui.set_note_folder_index(folder.map_or(0, |i| i as i32 + 1));
                    ui.set_note_created(format::date(note.created_at).into());
                    ui.set_note_edited(format::date(note.updated_at).into());
                }
                None => {
                    ui.set_has_note(false);
                    ui.set_selected_id(SharedString::new());
                }
            }
        }
        self.show_rows(ui);
        self.show_undo(ui);
    }

    /// Tells the user when a save did not go as planned and keeps the list current.
    pub(crate) fn after_flush(&self, ui: &AppWindow, flush: Flush) {
        match flush {
            Flush::Saved => self.refresh_notes(ui),
            Flush::Conflict => {
                ui.set_status(
                    "This note was changed by a sync; your last edit was not saved.".into(),
                );
                self.refresh_notes(ui);
                self.show_note(ui);
            }
            Flush::Failed => ui.set_status("Could not save the note. Trying again.".into()),
            Flush::Nothing => {}
        }
    }

    /// Enables or disables the Undo and Redo buttons.
    pub(crate) fn show_undo(&self, ui: &AppWindow) {
        let ws = self.ws.borrow();
        ui.set_can_undo(ws.can_undo());
        ui.set_can_redo(ws.can_redo());
    }

    /// Changes the open note; `rebuild` redraws the rows (not while the user is typing).
    pub(crate) fn edit(&self, ui: &AppWindow, rebuild: bool, change: impl FnOnce(&mut Note)) {
        self.ws.borrow_mut().edit_step(rebuild, change);
        self.show_undo(ui);
        if rebuild {
            self.show_rows(ui);
        }
    }

    /// An organizing change saved straight to the database, then the note is shown again.
    pub(crate) fn organize(
        &self,
        ui: &AppWindow,
        change: impl FnOnce(&mut Store, &str, i64) -> Result<(), stackpad_store::Error>,
    ) {
        let ok = self.ws.borrow_mut().organize(now_ms(), change);
        if !ok {
            ui.set_status("Write something first, then organize the note.".into());
        }
        self.refresh_notes(ui);
        self.show_note(ui);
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
    let settings_path = dir.join("settings.txt");
    let settings = Rc::new(RefCell::new(Settings::load(&settings_path)));
    let computer_name = paths::device_name(&env);
    let device_name = settings
        .borrow()
        .device_name
        .clone()
        .unwrap_or(computer_name);
    let identity = Identity::load_or_create(&dir.join("identity"), &device_name)?;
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

    let ctx = Ctx {
        store: store.clone(),
        ws: Rc::new(RefCell::new(Workspace::new(store.clone()))),
        folders: Rc::new(RefCell::new(Vec::new())),
    };
    let ui = AppWindow::new()?;
    ctx.refresh_folders(&ui);
    ctx.refresh_notes(&ui);
    refresh_paired(&ui, &host.peers);
    ui.set_status(format!("Listening on port {port}.").into());

    menu::install(&ui, &ctx, dir.clone());

    // --- settings ---
    ui.set_dark_mode(settings.borrow().dark);
    ui.set_device_name(
        settings
            .borrow()
            .device_name
            .clone()
            .unwrap_or_default()
            .into(),
    );
    ui.set_data_path(format!("Your notes are stored in {}", dir.display()).into());
    ui.set_app_info(
        format!(
            "Stackpad {} is listening for phones on port {port}. Pair and forget phones in Sync with phone.",
            env!("CARGO_PKG_VERSION")
        )
        .into(),
    );
    ui.on_theme_changed({
        let (weak, settings, path) = (ui.as_weak(), settings.clone(), settings_path.clone());
        move |dark| {
            settings.borrow_mut().dark = dark;
            let saved = settings.borrow().save(&path);
            if let Some(ui) = weak.upgrade() {
                if saved.is_err() {
                    ui.set_status("Could not remember the theme.".into());
                }
            }
        }
    });
    ui.on_rename_device({
        let (weak, settings, path) = (ui.as_weak(), settings.clone(), settings_path.clone());
        move |name| {
            settings.borrow_mut().device_name = settings::clean_name(&name);
            let saved = settings.borrow().save(&path);
            if let Some(ui) = weak.upgrade() {
                ui.set_device_name(
                    settings
                        .borrow()
                        .device_name
                        .clone()
                        .unwrap_or_default()
                        .into(),
                );
                ui.set_status(
                    if saved.is_ok() {
                        "Name saved. Restart Stackpad to use it on your phone."
                    } else {
                        "Could not save the name."
                    }
                    .into(),
                );
            }
        }
    });
    ui.on_open_data_folder({
        let (weak, dir) = (ui.as_weak(), dir.clone());
        move || {
            let opener = match std::env::consts::OS {
                "windows" => "explorer",
                "macos" => "open",
                _ => "xdg-open",
            };
            let result = std::process::Command::new(opener).arg(&dir).spawn();
            if let (Err(_), Some(ui)) = (result, weak.upgrade()) {
                ui.set_status("Could not open the data folder.".into());
            }
        }
    });

    // --- notes list ---
    ui.on_search({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move |_| {
            if let Some(ui) = weak.upgrade() {
                ctx.refresh_notes(&ui);
            }
        }
    });
    ui.on_filter_changed({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move || {
            if let Some(ui) = weak.upgrade() {
                ctx.refresh_notes(&ui);
            }
        }
    });
    ui.on_switch_view({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move |view| {
            if let Some(ui) = weak.upgrade() {
                let flush = ctx.ws.borrow_mut().close(now_ms());
                ctx.after_flush(&ui, flush);
                ui.set_view(view);
                ui.set_query(SharedString::new());
                ctx.show_note(&ui);
                ctx.refresh_notes(&ui);
            }
        }
    });
    ui.on_select_note({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move |id| {
            if let Some(ui) = weak.upgrade() {
                ui.set_sync_open(false);
                let flush = ctx.ws.borrow_mut().open(&id, now_ms());
                ctx.after_flush(&ui, flush);
                ctx.show_note(&ui);
            }
        }
    });
    ui.on_close_note({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move || {
            if let Some(ui) = weak.upgrade() {
                let flush = ctx.ws.borrow_mut().close(now_ms());
                ctx.after_flush(&ui, flush);
                ctx.show_note(&ui);
                ctx.refresh_notes(&ui);
            }
        }
    });
    ui.on_new_note({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move || {
            if let Some(ui) = weak.upgrade() {
                ui.set_sync_open(false);
                if ui.get_view() != 0 {
                    ui.set_view(0);
                    ctx.refresh_notes(&ui);
                }
                let flush = ctx.ws.borrow_mut().start_new(new_id(), new_id(), now_ms());
                ctx.after_flush(&ui, flush);
                ctx.show_note(&ui);
            }
        }
    });
    ui.on_create_folder({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move |name| {
            let Some(ui) = weak.upgrade() else { return };
            let made = locked(&ctx.store).create_folder(&new_id(), &name, now_ms());
            match made {
                Ok(Some(folder)) => {
                    ui.set_new_folder(SharedString::new());
                    ui.set_status(format!("Folder \"{}\" added.", folder.name).into());
                    ctx.refresh_folders(&ui);
                }
                Ok(None) => ui.set_status("Type a name for the folder first.".into()),
                Err(_) => ui.set_status("Could not add the folder.".into()),
            }
        }
    });

    // --- editing ---
    ui.on_title_edited({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move |text| {
            if let Some(ui) = weak.upgrade() {
                ctx.edit(&ui, false, |note| note.title = text.to_string());
            }
        }
    });
    ui.on_row_edited({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move |block, item, text| {
            if let Some(ui) = weak.upgrade() {
                ctx.edit(&ui, false, |note| {
                    editor::set_text(note, block as usize, item, &text)
                });
            }
        }
    });
    ui.on_row_toggled({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move |block, item| {
            if let Some(ui) = weak.upgrade() {
                ctx.edit(&ui, true, |note| {
                    editor::toggle(note, block as usize, item as usize)
                });
            }
        }
    });
    ui.on_row_add_item({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move |block| {
            if let Some(ui) = weak.upgrade() {
                ctx.edit(&ui, true, |note| {
                    editor::add_item(note, block as usize, new_id())
                });
            }
        }
    });
    ui.on_row_remove_item({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move |block, item| {
            if let Some(ui) = weak.upgrade() {
                ctx.edit(&ui, true, |note| {
                    editor::remove_item(note, block as usize, item as usize)
                });
            }
        }
    });
    ui.on_block_move({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move |block, delta| {
            if let Some(ui) = weak.upgrade() {
                ctx.edit(&ui, true, |note| {
                    editor::move_block(note, block as usize, delta);
                });
            }
        }
    });
    ui.on_block_delete({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move |block| {
            if let Some(ui) = weak.upgrade() {
                ctx.edit(&ui, true, |note| editor::delete_block(note, block as usize));
            }
        }
    });
    ui.on_block_level({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move |block| {
            if let Some(ui) = weak.upgrade() {
                ctx.edit(&ui, true, |note| editor::cycle_level(note, block as usize));
            }
        }
    });
    ui.on_add_block({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move |kind| {
            let (Some(ui), Some(kind)) = (weak.upgrade(), editor::NewBlock::from_index(kind))
            else {
                return;
            };
            ctx.edit(&ui, true, |note| editor::add_block(note, kind, &mut new_id));
        }
    });

    // --- organizing ---
    ui.on_tags_edited({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move |text| {
            if let Some(ui) = weak.upgrade() {
                let tags = editor::parse_tags(&text);
                ctx.organize(&ui, move |store, id, now| store.set_tags(id, &tags, now));
            }
        }
    });
    ui.on_folder_selected({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move || {
            let Some(ui) = weak.upgrade() else { return };
            let index = ui.get_note_folder_index();
            let folder = (index > 0)
                .then(|| {
                    ctx.folders
                        .borrow()
                        .get(index as usize - 1)
                        .map(|f| f.id.clone())
                })
                .flatten();
            ctx.organize(&ui, move |store, id, now| {
                store.set_folder(&[id.to_string()], folder.as_deref(), now)
            });
        }
    });
    ui.on_toggle_pin({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move || {
            if let Some(ui) = weak.upgrade() {
                let pin = !ui.get_pinned();
                ctx.organize(&ui, move |store, id, now| {
                    store.set_pinned(&[id.to_string()], pin, now)
                });
            }
        }
    });
    ui.on_toggle_archive({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move || {
            if let Some(ui) = weak.upgrade() {
                let archive = !ui.get_archived();
                ctx.organize(&ui, move |store, id, now| {
                    store.set_archived(&[id.to_string()], archive, now)
                });
            }
        }
    });
    ui.on_trash({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move || {
            if let Some(ui) = weak.upgrade() {
                ctx.organize(&ui, |store, id, now| store.move_to_trash(id, now));
            }
        }
    });
    ui.on_restore({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move || {
            if let Some(ui) = weak.upgrade() {
                ctx.organize(&ui, |store, id, now| store.restore_from_trash(id, now));
            }
        }
    });
    ui.on_delete_forever({
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move || {
            let Some(ui) = weak.upgrade() else { return };
            let id = ctx.ws.borrow().note().map(|n| n.id.clone());
            if let Some(id) = id {
                let _ = locked(&ctx.store).delete_forever(&id, now_ms());
            }
            ctx.ws.borrow_mut().close(now_ms());
            ctx.refresh_notes(&ui);
            ctx.show_note(&ui);
        }
    });

    // --- sync panel ---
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

    // Every second: save pending edits.
    let saver = Timer::default();
    saver.start(TimerMode::Repeated, Duration::from_secs(1), {
        let (weak, ctx) = (ui.as_weak(), ctx.clone());
        move || {
            if let Some(ui) = weak.upgrade() {
                let flush = ctx.ws.borrow_mut().flush(now_ms());
                ctx.after_flush(&ui, flush);
            }
        }
    });

    // Every half second: report finished syncs and hide an expired pairing code.
    let watcher = Timer::default();
    watcher.start(TimerMode::Repeated, Duration::from_millis(500), {
        let (weak, ctx, host) = (ui.as_weak(), ctx.clone(), host.clone());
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
                ctx.refresh_folders(&ui);
                ctx.refresh_notes(&ui);
                refresh_paired(&ui, &host.peers);
                // A note being typed in keeps its text; any other is shown as synced.
                if !ctx.ws.borrow().is_dirty() {
                    ctx.ws.borrow_mut().reload();
                    ctx.show_note(&ui);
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
    ctx.ws.borrow_mut().close(now_ms());
    listener.stop();
    Ok(())
}
