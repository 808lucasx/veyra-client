# Compatibility matrix

| Minecraft | Loader | Java | Launcher install | `veyra` mod | Cosmetics (cape and elytra) | PolyCompose |
|---|---|---|---|---|---|---|
| 1.8.9 | Ornithe (Fabric Loader 0.19.5, LegacyFabric LWJGL 2.9.4) | 25 | yes | built; dev run verified | cape only (no elytra in 1.8) | yes |
| 1.21.1 | Fabric | 21 | yes | built | yes | yes |
| 1.21.10 | Fabric | 21 | yes | built | yes | **no build** |
| 1.21.11 | Fabric | 21 | yes | built | yes | yes |
| 26.1.2 | Fabric | 25 | yes | built (`~26.1`) | yes | yes |
| 26.2 | Fabric | 25 | yes | built | yes | yes |
| 26.3 | Fabric | 25 | yes | built; dev run verified | yes | yes |

**Verification status:**

- **Builds:** all seven jars build.
- **Mixin targets:** remapped to intermediary on the obfuscated versions (checked in the 1.8.9, 1.21.1 and 1.21.10 jars).
- **Dev runs:**
  - 26.3 reaches the title screen.
  - 1.8.9 reaches the title screen and loads the catalog over TLS.
- **Cape and elytra rendering:** confirmed from 26.3 bytecode. The cape and wings layers draw `PlayerSkin.cape()/elytra().texturePath()`.
- **Not yet verified in game:** cape rendering on a real account. This needs Microsoft sign-in, which is blocked until `VEYRA_MSA_CLIENT_ID` is set.
