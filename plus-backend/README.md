# Veyra social and cosmetics service

This service handles friends, the wardrobe catalog and the cosmetics players see on each other. It builds on [Polyfrost’s plus-backend](https://github.com/Polyfrost/plus-backend).

For a local setup, start with the [example environment file](.env.example). Keep database credentials, storage keys and admin tokens out of Git.

## Import the five MINECON capes

On the server, supply the original 64 × 32 PNGs in a directory outside the repository. Use filenames matching `MINECON_<year>_Cape*.png`.

Set `VEYRA_PLUS_ADMIN_TOKEN` to a token with cosmetic management access. From the repository root, run the [catalog importer](veyra/seed-catalog.py) with the path to your PNGs.

```sh
python3 plus-backend/veyra/seed-catalog.py --minecon /path/to/capes
```

The importer checks for existing entries. Sign in and open **Wardrobe → Capes → Veyra** to check the result.

## License and contributions

The service uses the [AGPL v3 license](LICENSE). The [obj-mesh package](obj-mesh/Cargo.toml) specifies GPL v3 or later.

Unless you explicitly state otherwise, any contribution intentionally submitted for inclusion in the
work by you shall be licensed as above, without any additional terms or conditions.
