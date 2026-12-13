fn main() {
    slint_build::compile("ui/app.slint").expect("the window description does not compile");
    embed_icon();
}

/// Gives stackpad.exe its icon in Explorer, the taskbar and shortcuts (Windows only).
#[cfg(windows)]
fn embed_icon() {
    println!("cargo:rerun-if-changed=assets/icon.ico");
    winresource::WindowsResource::new()
        .set_icon("assets/icon.ico")
        .compile()
        .expect("could not embed the app icon");
}

#[cfg(not(windows))]
fn embed_icon() {}
