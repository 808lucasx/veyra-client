# Veyra client mod

The in-game half of Veyra Client: main menu, lobby, wardrobe, cosmetics and emotes, pause menu,
settings and onboarding, for every supported Minecraft version.

It is a fork of [PolyPlus](https://github.com/Polyfrost/PolyPlus) by Polyfrost, the companion mod
of OneClient, renamed to Veyra (package `gg.veyra`, mod id `veyra`) and pointed at the Veyra backend
(`https://89.144.42.173/veyra/plus`). PolyPlus is licensed under the GNU GPL v3; so is this fork
(see `LICENSE.md`). Polyfrost's logos are replaced with Veyra's.

Differences from upstream:
- Backend, data and legal URLs point at the Veyra server; the cosmetics catalog and files are
  served to signed-in players only (`network/http/BackendAuth.kt`).
- Crash reports go nowhere unless `VEYRA_SENTRY_DSN` is set; Microsoft sign-in uses the Azure app id
  the Veyra launcher passes in `VEYRA_MSA_CLIENT_ID`.
- Epic Online Services natives (voice, P2P hosting) are not shipped.

## Upstream README

PolyPlus is the companion mod for OneClient. It adds OneClient's online features to the game.

### Host a world

Pick a world from the main menu, or use the button that replaces "Open to LAN", and your friends can join without any port forwarding (they need PolyPlus too).

- Choose the game mode and whether cheats are allowed
- Invite single friends, a group or your party
- Share your resource pack with everyone who joins using `/polyplus sharepack`
- Works with Simple Voice Chat
- Regular LAN hosting is still there

### Friends and chat

Open the Social menu with `Shift+P`, or from the lobby.

- Add friends by username
- Direct messages and group chats
- Block players
- See your world invites and rejoin worlds you were invited to

### Cosmetics

Capes, wings, head and face items, gloves, feet, auras, back and shoulder items, plus pets on modern versions and emotes from an emote wheel.

- Try things on in the wardrobe and buy new ones from the marketplace
- Choose whose cosmetics you see for each type: everyone, friends only, just yourself or nobody
- A badge on nametags and in the tab list shows who else uses PolyPlus

### Parties and voice chat

Start a party with your friends and it follows you between worlds and servers.

- Voice chat for the whole party, with voice activity or push to talk (`V`)
- Proximity mode, where you hear party members from the direction they're standing in
- Play Together moves everyone to the leader's server or hosted world
- Your party sees your lobby scene, and you can share your own captures with them
- Ping blocks, players and dropped items with middle click, or hold it for a wheel of ping types

### The lobby

The main menu is a live 3D lobby made from places you've played. While you play, PolyPlus saves scenes from your worlds and servers, and the lobby rebuilds one behind the menu and puts your player in it.

- Pages for multiplayer, singleplayer, your wardrobe, the cosmetics marketplace, friends, stats and news from the Polyfrost blog
- Browse and watch your Replay Mod or Flashback recordings from the Replays page
- Pick how the scene reveals itself, what time of day it shows and which music plays
- Save the spot you're standing on as a scene, rename scenes and pin the one you like most
- Switch to the classic PolyPlus main menu (Quickplay, featured servers and a player preview) or back to vanilla

### Pause screen

The pause screen shows your player next to the menu and has shortcuts to the wardrobe, your party and your replay recording. There's a compact style too, or you can keep the vanilla one with PolyPlus's buttons beside it.

### Chat emoji

Type a shortcode like `:sob:` and it turns into an emoji. You get suggestions while you type, and there's a picker next to the chat box.

### Extras

- A first launch setup screen for toggle sprint, motion blur, GUI scale and other OneClient mods
- A branded loading screen
- A warning when your memory allocation is hurting performance
- A raw input switch in the controls screen (1.8.9)

## Terms of Service

The online features need you to accept the Polyfrost [Terms of Service](https://polyfrost.org/legal/terms) and [Privacy Policy](https://polyfrost.org/legal/privacy). If you decline, parties, voice, hosting, friends, chat and cosmetics stay off. You can change your answer under Privacy in the PolyPlus settings.

## Compatibility

PolyPlus doesn't work together with Auto Reauth or with wWaypoints older than 0.8.0.

## Supported versions

- Minecraft 1.8.9 on Ornithe.
- Minecraft 1.21.1, 1.21.11, and 26.1-26.3 on Fabric.

PolyPlus needs [OneConfig](https://modrinth.com/mod/oneconfig), the Compose Multiplatform mod and Fabric Language Kotlin. The Fabric builds also need Fabric API.

## Support

- Report bugs and ask questions on the [Polyfrost Discord](https://polyfrost.org/discord).
- Check [Polyfrost Status](https://status.polyfrost.org/) if a Polyfrost service is down.
