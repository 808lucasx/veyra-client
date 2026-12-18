# Credits and licenses

Veyra grew out of several open-source projects. We’re grateful to Polyfrost and the contributors who built and maintained them.

| Veyra component | Based on | License text |
| --- | --- | --- |
| [Desktop launcher](launcher/) | [OneLauncher](https://github.com/Polyfrost/OneLauncher) | [GNU GPL v3](launcher/LICENSE) |
| [In-game mod](client/) | [PolyPlus](https://github.com/Polyfrost/PolyPlus) and the [OneClient bundle manager](https://github.com/Polyfrost/OneClient/pull/5) | [GNU GPL v3](client/LICENSE.md) |
| [Launcher API](backend/) | Veyra’s launcher service | [GNU AGPL v3](backend/LICENSE) |
| [Social and cosmetics service](plus-backend/) | [plus-backend](https://github.com/Polyfrost/plus-backend) | [GNU AGPL v3](plus-backend/LICENSE) |

The [root license](LICENSE) contains the GPL v3 text. Both server directories include their own AGPL v3 texts. Some packages have separate terms, including [obj-mesh](plus-backend/obj-mesh/Cargo.toml), which specifies GPL v3 or later.

## Other contributions

- The mod’s particle engine is a port of the Bedrock particles in McHorse’s [Blockbuster](https://github.com/mchorse/blockbuster) and [Emoticons](https://github.com/mchorse/emoticons) (GNU GPL v3), with math from [McLib](https://github.com/mchorse/mclib) (MIT).
- The launcher’s [attribution file](launcher/ATTRIBUTION.md) preserves the original copyright notices, library credits and branding terms.
- Some [launcher metadata](backend/static/launcher/) was adapted from Polyfrost’s [DataStorageV2](https://github.com/Polyfrost/DataStorageV2).
- The [Veyra icon generator](launcher/tools/GenerateIcons.java) produces the artwork used across the launcher, mod and website.

The licenses above describe the source code. Check the original terms for third-party artwork, trademarks and cosmetic assets before reusing them.
