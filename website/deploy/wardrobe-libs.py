"""Download pinned browser dependencies with their MIT licenses. Run before deploying."""
import hashlib
import io
from pathlib import Path
import tarfile
import urllib.request

dest = Path(__file__).resolve().parents[1] / "assets/cosmetics/vendor"
dest.mkdir(parents=True, exist_ok=True)
for package, version, path, checksum in (
    ("three", "0.169.0", "build/three.module.min.js", "c86d0937570fb425d981e156ddf919c43dbc45d4e91fd7c8dd0de56723b3ec71"),
    ("fflate", "0.8.2", "esm/browser.js", "61fd5061e2fc8e5e3e3129f7f2fec7bd78a313e1bf4becbf1cc1cc9998d141dc"),
):
    url = f"https://registry.npmjs.org/{package}/-/{package}-{version}.tgz"
    with urllib.request.urlopen(url, timeout=30) as response:
        data = response.read()
    if hashlib.sha256(data).hexdigest() != checksum:
        raise ValueError(package)
    with tarfile.open(fileobj=io.BytesIO(data)) as archive:
        for member, suffix in [(path, ".js"), ("LICENSE", "-LICENSE.txt")]:
            (dest / (package + suffix)).write_bytes(archive.extractfile("package/" + member).read())

