#!/usr/bin/env python3
"""Writes downloads.json for the Veyra website from the latest launcher release on GitHub.

Run by veyra-site-downloads.timer. Leaves the existing file alone on any error.
"""
import json
import os
import sys
import tempfile
import urllib.request

REPO = "808lucasx/veyra-client"
OUT = os.environ.get("VEYRA_SITE_DOWNLOADS", "/var/www/veyra-site/downloads.json")


def main() -> int:
    req = urllib.request.Request(
        f"https://api.github.com/repos/{REPO}/releases?per_page=20",
        headers={"Accept": "application/vnd.github+json", "User-Agent": "veyra-site"},
    )
    with urllib.request.urlopen(req, timeout=30) as resp:
        releases = json.load(resp)

    launcher = next(
        (r for r in releases if r.get("tag_name", "").startswith("launcher-v") and not r.get("draft") and not r.get("prerelease")),
        None,
    )
    if launcher is None:
        print("no launcher release found", file=sys.stderr)
        return 1

    def asset(suffix: str):
        for a in launcher.get("assets", []):
            if a["name"].endswith(suffix):
                return a["browser_download_url"]
        return None

    data = {
        "version": launcher["tag_name"].removeprefix("launcher-v"),
        "page": launcher.get("html_url"),
        "windows": asset("_windows_x86_64.exe"),
        "linux_appimage": asset("_linux_x86_64.AppImage"),
        "linux_deb": asset("_linux_x86_64.deb"),
    }

    directory = os.path.dirname(OUT)
    fd, tmp = tempfile.mkstemp(dir=directory, prefix=".downloads-")
    with os.fdopen(fd, "w") as f:
        json.dump(data, f, indent=2)
    os.chmod(tmp, 0o644)
    os.replace(tmp, OUT)
    print(f"downloads.json -> {data['version']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
