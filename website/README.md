# Veyra website

Static site served at `https://89.144.42.173/` from `/var/www/veyra-site` (the `DocumentRoot` of the
443 vhost in `/etc/apache2/sites-enabled/blacklist-ip-ssl.conf`).

- The server sends a strict CSP (`script-src 'self'; style-src 'self'`), so keep all CSS and JS in
  `assets/`: no inline `<script>`, `<style>` or `style=""`.
- Top-level paths the vhost lets through are listed in its `RewriteCond %{REQUEST_URI}`. Add new top-level
  files or folders there, or put them under `assets/`.
- Download buttons read `/downloads.json`. `veyra-site-downloads.timer` regenerates it every 15 minutes from
  the latest `launcher-v*` GitHub release (`deploy/veyra-site-downloads.py`, installed in `/opt/veyra-site`).

## Deploy

```sh
scp index.html favicon.svg root@89.144.42.173:/var/www/veyra-site/
scp -r assets root@89.144.42.173:/var/www/veyra-site/
```

- `assets/shots/`: lobby screenshots captured from the 26.3 client at 1920x1080 (window hidden), converted to JPEG.
  Check them for personal info (the system media widget shows what is playing) before publishing.
- `assets/mods/`: mod icons from Modrinth, hosted here because the CSP only allows same-origin images.
- `assets/fonts/Outfit-Bold.ttf`: the client's heading font (SIL Open Font License).

## Previous site

The Slinky Stats dashboard that used to live at `/stats/` is backed up in
`/root/slinky-stats-website-backup-20261211` (`RESTORE.txt` has the steps). Its upload API,
`slinky-stats-api` at `/stats/api/`, and `/slinky/` are still served.

## Cosmetics

The fitting room lives at `/assets/cosmetics/`. The public homepage runs the Dusk theme, which differs from the older local index. Use `deploy/link-dusk-wardrobe.py` once on an unmodified Dusk installation to add the links and back up the original home page. Keep the existing live home page when updating the fitting room.

- Run `python3 website/deploy/wardrobe-libs.py` before a fresh deployment to install the pinned Three.js and fflate browser modules with their licenses. Deploy the cosmetics HTML, CSS, JS and vendor directory together. The stage also uses the Dusk valley image, Veyra logo and Outfit font.
- Install `deploy/veyra-catalog.py` under `/opt/veyra-site` and its matching service and timer under `/etc/systemd/system`. Run `systemctl daemon-reload`, `systemctl start veyra-catalog.service` and `systemctl enable --now veyra-catalog.timer`. It refreshes the generated public catalog every 15 minutes. The browser reads the same public asset URLs as the client.
- Skin lookup sends only the submitted Java username to MCHeads through an anonymous image request. The page uses WebGL 2, reads legacy and slim skin layouts, and keeps outfit choices in memory. The renderer supports numeric keyframes and a subset of idle Molang expressions. Game state, some effects and animation interpolation may differ from the client.
- Check the home and mobile links, search for MINECON, load a slim and a legacy skin, combine a cape with a hat, and test a prop emote and a wing design. Production CSP must permit self-hosted scripts and images from https://mc-heads.net.
