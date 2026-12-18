#!/usr/bin/env python3
"""Build app/src/main/assets/gamedb.sqlite from a libretro-db.sqlite (e.g. the one inside Lemuroid's APK).

Usage: python3 tools/build_gamedb.py <libretro-db.sqlite>
Output table: games(sys, name, rom, crc, norm, dev) with indexes for CRC, ROM filename and normalized name.
`norm` must match core/NameNorm.normalize() exactly (tested in NameNormTest via shared examples).
"""
import re
import sqlite3
import sys
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "app/src/main/assets/gamedb.sqlite"
KEEP = {"nes", "snes", "n64", "gb", "gbc", "gba", "nds", "md", "sms", "gg", "scd", "pce", "psx", "psp",
        "fbneo", "mame2003plus", "ngp", "ngc", "ws", "wsc", "atari2600", "atari7800", "lynx"}
TAGS = re.compile(r"\([^)]*\)|\[[^\]]*\]")
NON_ALNUM = re.compile(r"[^a-z0-9]+")


def normalize(s: str) -> str:
    s = re.sub(r"\.[A-Za-z0-9]{1,4}$", "", s)  # extension
    s = TAGS.sub(" ", s).lower().replace("&", " and ")
    return NON_ALNUM.sub("", s)


def rank(name: str) -> int:
    """Lower is better: prefer clean No-Intro dumps from USA/World/Europe."""
    r = 50
    for i, region in enumerate(["(USA", "(World", "(Europe", "(Japan"]):
        if region in name:
            r = i * 10
            break
    if "[" in name or "(Beta" in name or "(Proto" in name or "(Pirate" in name or "(Unl" in name or "(Hack" in name:
        r += 100
    return r + len(TAGS.findall(name))  # fewer extra tags = more "canonical" release


def main(src: str):
    OUT.unlink(missing_ok=True)
    s = sqlite3.connect(src)
    o = sqlite3.connect(OUT)
    o.execute("CREATE TABLE games (sys TEXT NOT NULL, name TEXT NOT NULL, rom TEXT, crc TEXT, norm TEXT, dev TEXT, rank INTEGER)")
    rows = []
    for name, system, rom, dev, crc in s.execute("SELECT name, system, romName, developer, crc32 FROM games"):
        if system not in KEEP or not name:
            continue
        rows.append((system, name, (rom or "").lower(), (crc or "").upper() or None, normalize(name), dev, rank(name)))
    o.executemany("INSERT INTO games VALUES (?,?,?,?,?,?,?)", rows)
    o.execute("CREATE INDEX i_crc ON games(crc)")
    o.execute("CREATE INDEX i_rom ON games(sys, rom)")
    o.execute("CREATE INDEX i_norm ON games(sys, norm, rank)")
    # Android's SQLiteDatabase expects this table when opening without NO_LOCALIZED_COLLATORS.
    o.execute("CREATE TABLE android_metadata (locale TEXT)")
    o.execute("INSERT INTO android_metadata VALUES ('en_US')")
    o.commit()
    o.execute("VACUUM")
    o.close()
    print(f"{len(rows)} games -> {OUT} ({OUT.stat().st_size / 1e6:.1f} MB)")


if __name__ == "__main__":
    main(sys.argv[1])
