# Changelog

Veyra Client launcher. Earlier history belongs to upstream OneLauncher (see `UPSTREAM.md`).

## 0.3.1 (2026-12-18)

- Restore missing bundle mods when a Minecraft version stops receiving bundles.
- Replace damaged cached downloads and fix startup on systems with `OPENSSL_ia32cap` set.
- Control automatic cloud sync in launcher settings. Existing synced instances retain their preferences.
- Refresh version artwork after startup, show the back button's destination and log game exits.
- Include the Minecraft version and loader with Modrinth downloads.

## 0.3.0 (2026-12-16)

Includes OneLauncher 2.15.0 and the fixes made after it.

### New

- `veyra` command line tool: manage and launch instances, mods, accounts, Java and settings from a terminal. It is a separate download on the release page.
- Environment variables, globally and per instance
- Duplicate an instance in its settings
- Sort versions by Minecraft version, and search installed mods by author
- Import resource packs and shaders with "From Minecraft"
- Thread dump button on the live log, and a setting for how much log is kept
- Drop a skin file on the launcher to add it
- GameMode and MangoHud switches on Linux

### Fixed

- Unpacking big modpacks is much faster, and mods a pack lists as switched off stay off
- CurseForge mods that block downloads can be added by hand
- Interrupted downloads of Java and game files resume or retry
- Bundle updates keep the loader version you picked and no longer switch off a mod you run
- A failed sign-in renewal is no longer retried on every request
- Stop lets the game save first on Windows
- Crash reports name damaged files, bad Java flags and low memory more clearly
- The wardrobe preview shows glowing capes
- The custom Veyra endpoint setting has its name and description again

## 0.2.3 (2026-12-14)

### Minecraft folders

- Open Versions, click the gear beside Play and scroll to Content. You can now use the official Minecraft resource pack folder, screenshot folder or both. Each instance has its own switches.
- Resource packs change on the next launch. Veyra Client 1.0.17 and later can also save F2 screenshots to the official folder and show them in the launcher gallery.
- Both switches start off. Switching back leaves all files where they are. Worlds, mods and settings stay in their usual folders.

## 0.2.2 (2026-12-12)

### Fixes

- Downloads work on networks with broken DNS: when your DNS server cannot look up Mojang's download servers, the launcher retries the lookup over HTTPS through Cloudflare and Google. This fixes the "Some files could not be downloaded" error for many users behind unreliable or filtering resolvers.

## 0.2.1 (2026-12-12)

### Fixes

- Discord rich presence keeps showing "Playing Veyra" after the launcher closes on launch: the game now sends it itself.

## 0.2.0 (2026-12-12)

### Features

- The 3D wardrobe draws OBJ cosmetics: cosmetics, pets and emote props made from OBJ models now show in the wardrobe preview.

### Fixes

- Discord rich presence shows you as playing Veyra, with the Veyra logo. Turn it on or off under Settings → Discord RPC.

## 0.1.1 (2026-12-11)

### Fixes

- Each Minecraft version keeps its own settings: Veyra installs no longer share one game folder, so switching between 1.8.9 and newer versions stops resetting options and mod settings. On its first launch after the update each version gets its own folder with a copy of your current settings and servers.

## 0.1.0 (2026-12-08)

### Features

- First Veyra Client release, based on OneLauncher 2.14.1
- Microsoft account sign-in
- Free Wardrobe: every Veyra cosmetic can be equipped by everyone
- Veyra bundles install the Veyra client mod on 1.8.9, 1.21.1, 1.21.10, 1.21.11, 26.1.2, 26.2 and 26.3
- Signed self-updates from GitHub Releases
