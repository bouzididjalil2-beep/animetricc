#!/usr/bin/env python3
"""Package verified anime cover images as offline Android assets.

The catalogue metadata is sourced from the anime-mapper dataset. Cover bytes are
retrieved only from the image hosts already present in that dataset, validated,
normalized to WebP, and indexed by MAL ID.
"""
import concurrent.futures
import io
import json
import os
import time
import urllib.parse
import urllib.request
from pathlib import Path
from PIL import Image, ImageOps

ROOT = Path("app/src/main/assets")
OUT = ROOT / "anime-covers"
INDEX = ROOT / "anime-index.json"
OUT.mkdir(parents=True, exist_ok=True)
ALLOWED_TYPES = {"TV", "MOVIE", "OVA", "ONA", "SPECIAL", "TV_SPECIAL", "TV_SHORT"}
ALLOWED_HOSTS = {"cdn.myanimelist.net", "media.kitsu.app", "s4.anilist.co"}

rows = json.loads(INDEX.read_text(encoding="utf-8"))
# Match the exact initial 1,000-title shelf order used by OfflineAnimeCatalog:
# valid TV/movie/OVA/ONA/special entries, highest catalogue score first.
candidates = []
seen = set()
for item in rows:
    try:
        mal_id = int(item.get("id") or 0)
        title = str(item.get("title") or "").strip()
        url = str(item.get("image") or "").strip()
        kind = str(item.get("type") or "").upper().replace(" ", "_")
        host = urllib.parse.urlparse(url).hostname or ""
        score = float(item.get("score") or 0)
        if mal_id > 0 and title and url and kind in ALLOWED_TYPES and host in ALLOWED_HOSTS and mal_id not in seen:
            seen.add(mal_id)
            candidates.append((score, mal_id, url))
    except Exception:
        continue
candidates.sort(key=lambda x: x[0], reverse=True)
records = [(mal_id, url) for _, mal_id, url in candidates[:1000]]

def fetch_cover(record):
    mal_id, url = record
    target = OUT / (str(mal_id) + ".webp")
    if target.exists() and target.stat().st_size > 500:
        return mal_id, True, "cached"
    request = urllib.request.Request(url, headers={
        "User-Agent": "ANIMETRIC/1.0 (offline cover packaging)",
        "Accept": "image/avif,image/webp,image/apng,image/*,*/*;q=0.8",
    })
    for attempt in range(4):
        try:
            with urllib.request.urlopen(request, timeout=25) as response:
                raw = response.read(8 * 1024 * 1024 + 1)
            if len(raw) > 8 * 1024 * 1024:
                raise ValueError("image too large")
            image = Image.open(io.BytesIO(raw))
            image.load()
            image = ImageOps.exif_transpose(image)
            if image.width < 80 or image.height < 100:
                raise ValueError("image dimensions too small")
            image.thumbnail((600, 900), Image.Resampling.LANCZOS)
            if image.mode not in ("RGB", "RGBA"):
                image = image.convert("RGB")
            temp = target.with_suffix(".tmp")
            image.save(temp, format="WEBP", quality=89, method=5)
            temp.replace(target)
            return mal_id, True, "downloaded"
        except Exception as exc:
            if attempt == 3:
                return mal_id, False, str(exc)[:120]
            time.sleep(0.4 * (attempt + 1))
    return mal_id, False, "failed"

print(f"Preparing the top {len(records)} verified catalogue covers from approved image hosts.", flush=True)
ok = 0
failed = []
with concurrent.futures.ThreadPoolExecutor(max_workers=18) as pool:
    for done, result in enumerate(pool.map(fetch_cover, records), 1):
        mal_id, success, detail = result
        if success:
            ok += 1
        else:
            failed.append((mal_id, detail))
        if done % 500 == 0:
            print(f"Cover images: {done}/{len(records)} processed; {ok} ready; {len(failed)} unavailable.", flush=True)

ids = sorted(int(p.stem) for p in OUT.glob("*.webp") if p.stat().st_size > 500)
(ROOT / "anime-covers-index.txt").write_text("\n".join(map(str, ids)) + "\n", encoding="utf-8")
(ROOT / "ANIME-COVER-SOURCES.txt").write_text(
    "ANIMETRIC offline cover cache\n"
    "Catalogue metadata: anime-mapper dataset (see ANIME-CATALOG-LICENSE.txt).\n"
    "Cover image URLs are supplied by that dataset and retrieved from MyAnimeList CDN, "
    "Kitsu media CDN, or AniList CDN; each image is matched by the catalogue's MAL ID.\n"
    "Artwork remains the property of its respective copyright holders. This file is source "
    "attribution, not a grant of rights to the artwork.\n",
    encoding="utf-8"
)
print(f"OFFLINE_COVER_RESULT total={len(records)} packaged={len(ids)} failed={len(failed)}", flush=True)
if len(ids) < max(900, int(len(records) * 0.90)):
    print("WARNING: fewer than 80% of catalogue covers were packaged.", flush=True)
