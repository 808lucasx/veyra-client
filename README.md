<p align="center">
  <img src="website/favicon.svg" width="100" height="100" alt="Veyra logo">
</p>

<h1 align="center">Veyra Client</h1>

<p align="center">
  A free, open-source launcher and in-game client for Minecraft Java Edition.
</p>

<p align="center">
  <strong><a href="https://github.com/808lucasx/veyra-client/releases/tag/launcher-v0.2.2">Download for Windows or Linux</a></strong>
  &nbsp; · &nbsp; <a href="https://github.com/808lucasx/veyra-client/releases">All releases</a>
  &nbsp; · &nbsp; <a href="https://github.com/808lucasx/veyra-client/issues">Report a bug</a>
</p>

## Your first game

1. **Install the launcher.** Download the `.exe` for Windows or the `.AppImage` or `.deb` for Linux. All three builds are for 64-bit x86 computers.
2. **Sign in with Microsoft.** Choose your Minecraft version in the launcher and start the game.
3. **Open the Wardrobe.** Try on a cape, pick a pet, or find an emote to greet your friends. Every cosmetic is free.

Other Veyra players can see what you wear. Your choices stay in Veyra and leave your Minecraft profile unchanged.

Looking for the five MINECON capes? Open **Wardrobe → Capes → Veyra**.

## Working on Veyra

Each part has its own guide. If you’re here to fix a bug, start with the part where you saw it.

| Project | What you’ll find | License |
| --- | --- | --- |
| [Launcher](launcher/) | Desktop app, sign-in and game installation | [GPL v3](launcher/LICENSE) |
| [Client mod](client/) | Menus, HUD, wardrobe and animations | [GPL v3](client/LICENSE.md) |
| [Launcher API](backend/) | Authentication, version metadata and static files | [AGPL v3](backend/LICENSE) |
| [Social and cosmetics service](plus-backend/) | Friends, cosmetic assets and equipped items | [AGPL v3](plus-backend/LICENSE) |

When [reporting a problem](https://github.com/808lucasx/veyra-client/issues/new), please include your operating system, Minecraft version and the steps that made it happen. For a wardrobe issue, the item name and a screenshot help too. Remove account details and tokens from any logs you share.

## Credits and licensing

Veyra builds on work by Polyfrost and its contributors. Thank you to everyone who made OneLauncher, PolyPlus and the services behind them available as open source.

See [credits and licenses](CREDITS.md) for the original projects, individual package licenses and third-party notices.

Veyra is an independent project. It isn’t affiliated with Mojang or Microsoft.
