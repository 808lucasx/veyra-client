fn main() {
    #[cfg(windows)]
    {
        let mut res = winresource::WindowsResource::new();
        res.set_icon("icons/icon.ico");

        let version = env!("CARGO_PKG_VERSION");
        res.set("CompanyName", "Veyra");
        res.set("ProductName", "Veyra Client");
        res.set("FileDescription", "Veyra Client");
        res.set("LegalCopyright", "© 2026 Veyra. Based on OneLauncher © Polyfrost (GPL-3.0)");
        res.set("OriginalFilename", "veyra_app.exe");
        res.set("InternalName", "veyra_app");
        res.set("FileVersion", version);
        res.set("ProductVersion", version);

        res.compile()
            .expect("failed to embed Windows icon resource");
    }
}
