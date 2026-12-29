#!/usr/bin/env python3
"""Extracts remote profiles from the source datasets into work/extracted.jsonl.

Needs Python 3.14+ (the infrared-protocols library does). See README.md and docs/IR_DATA_SOURCES.md.
"""
import argparse
import base64
import binascii
import collections
import csv
import enum
import importlib
import inspect
import json
import pathlib
import re
import subprocess
import sys

HERE = pathlib.Path(__file__).resolve().parent
WORK = HERE / "work"

# Flipper-IRDB adopted CC0 in this commit and states that earlier contributions are not covered by it.
FLIPPER_CC0_COMMIT = "2319685f2cbf0cd3f809609622cade14d24fb819"

BRAND_FIXES = {"Grunding": "Grundig", "OPTOMA": "Optoma", "CLOSUNT": "Closunt", "IRIS OHYAMA": "Iris Ohyama",
               "SIBRILLE": "Sibrille", "PRORECK": "Proreck", "PolkAudio": "Polk Audio", "ProBreeze": "Pro Breeze",
               "MontgomeryWard": "Montgomery Ward", "Fossi Audio": "Fosi Audio", "Silver Crest": "Silvercrest",
               "TOPTRO": "Toptro", "Super Fan": "Superfan", "GE": "General Electric"}


def profile(source, path, category, brand, model, commands):
    brand = re.sub(r"\s+", " ", brand.replace("_", " ")).strip()
    return {"source": source, "path": str(path), "category": category, "brand": BRAND_FIXES.get(brand, brand),
            "model": re.sub(r"\s+", " ", model.replace("_", " ")).strip(" .-") or "Unknown model", "commands": commands}


# --- SmartIR (MIT) ---------------------------------------------------------------------------------------------------

SMARTIR_AUDIO = {1041, 1120, 1121, 1122, 1123, 1124, 1140, 1160, 1161, 1162, 1280, 1400, 1420, 1421, 1460, 1461, 1480,
                 1500, 1520, 1580, 1660, 8100, 9999}
SMARTIR_SET_TOP = {1200, 1220, 1320, 7460}
SMARTIR_PROJECTOR = {1360, 1540}


def broadlink(code):
    """Decodes a Broadlink packet to (repeat, microseconds). Returns None for radio packets and damaged text."""
    try:
        data = base64.b64decode(re.sub(r"\s", "", code) + "===")
    except binascii.Error:
        return None
    if len(data) < 8 or data[0] != 0x26:
        return None
    end = 4 + int.from_bytes(data[2:4], "little")
    ticks, i = [], 4
    while i < min(end, len(data)):
        if data[i]:
            ticks.append(data[i])
            i += 1
        else:
            ticks.append(int.from_bytes(data[i + 1:i + 3], "big"))
            i += 3
    return data[1], [round(t * 8192 / 269) for t in ticks if t]


def smartir():
    root = WORK / "smartir" / "codes"
    for kind in ("media_player", "fan", "light"):
        for path in sorted((root / kind).glob("*.json"), key=lambda p: int(p.stem)):
            device = json.loads(path.read_text(encoding="utf-8-sig"))
            number = int(path.stem)
            category = {"fan": "FAN", "light": "LIGHT"}.get(kind) or (
                "AUDIO" if number in SMARTIR_AUDIO else "SET_TOP_BOX" if number in SMARTIR_SET_TOP
                else "PROJECTOR" if number in SMARTIR_PROJECTOR else "TV")
            flat = []

            def walk(prefix, node):
                for name, value in node.items():
                    if isinstance(value, dict):
                        # "default" and "sources" only group buttons; a fan direction is part of the button's name.
                        walk(prefix if name in ("default", "sources") else f"{name} ", value)
                    elif isinstance(value, str) and value.strip():
                        flat.append((prefix + str(name), value))

            walk("", device["commands"])
            by_name = dict(flat)
            same_power = by_name.get("on") is not None and by_name.get("on") == by_name.get("off")
            commands = []
            for name, code in flat:
                name = re.sub(r"^(?:channel|ch)\s*(\d)$", r"\1", name, flags=re.I)
                if same_power and name in ("on", "off"):
                    if name == "off":
                        continue
                    name = "Power"
                encoding = device["commandsEncoding"]
                if encoding == "Base64":
                    packet = broadlink(code)
                    if packet is None:
                        continue
                    commands.append({"name": name, "raw": packet[1], "sends": packet[0] + 1})
                elif encoding == "Raw":
                    raw = [abs(int(float(v))) for v in re.findall(r"-?\d+(?:\.\d+)?", code)]
                    commands.append({"name": name, "raw": [v for v in raw if v]})
                elif encoding == "Pronto":
                    commands.append({"name": name, "pronto": code})
            models = [str(m).strip() for m in device["supportedModels"]]
            yield profile("smartir", path.relative_to(root.parent), category, device["manufacturer"],
                          ", ".join(m for m in dict.fromkeys(models) if m.lower() != "unknown"), commands)


# --- Home Assistant infrared-protocols (MIT) -------------------------------------------------------------------------

HA_CATEGORIES = [  # First match on "<brand>/<module>" wins. Modules not listed here are appliances we don't cover.
    (r"/tv$|/aquos_tv$", "TV"), (r"^sony/bluray$|^pioneer/dvd$", "DISC_PLAYER"), (r"projector$", "PROJECTOR"),
    (r"/fan$|^dyson/", "FAN"), (r"^generic/led/generic|/light$|ceiling_light$", "LIGHT"),
    (r"^edifier/(?!models)|/home_theater$|^marantz/audio$|^nad/|^persang/", "AUDIO"),
]


def home_assistant():
    root = WORK / "infrared-protocols"
    sys.path.insert(0, str(root))
    codes = root / "infrared_protocols" / "codes"
    for path in sorted(codes.rglob("*.py")):
        key = path.relative_to(codes).with_suffix("").as_posix()
        category = next((c for pattern, c in HA_CATEGORIES if re.search(pattern, key)), None)
        if category is None:
            continue
        module = importlib.import_module("infrared_protocols.codes." + key.replace("/", "."))
        for cls_name, cls in inspect.getmembers(module, inspect.isclass):
            if cls.__module__ != module.__name__ or not issubclass(cls, enum.Enum) or not hasattr(cls, "to_command"):
                continue
            commands = []
            for member in cls:
                command = member.to_command()
                commands.append({"name": member.name, "carrier": command.modulation,
                                 "raw": [abs(t) for t in command.get_raw_timings()]})
            if not commands:
                continue
            brand, stem = key.split("/")[0], key.split("/")[-1]
            nice = {"lg": "LG", "nad": "NAD", "benq": "BenQ"}.get(brand, brand.replace("_", " ").title())
            model = {"tv": "TV (standard codes)", "aquos_tv": "AQUOS TV", "home_theater": "Home theater",
                     "audio": "Amplifiers and receivers", "bluray": "Blu-ray player", "dvd": "DVD player",
                     "projector": "Projector", "fan": "Fan", "light": "Light", "speaker": "Speaker",
                     "ceiling_light": "Ceiling light"}.get(stem, stem.replace("generic_", "").replace("_", " ").upper()
                                                           if brand != "generic" else stem.replace("generic_", "LED strip "))
            if cls_name.endswith("JP"):
                model += ", Japan"
            yield profile("ha-infrared-protocols", f"codes/{key}.py#{cls_name}", category, nice, model, commands)


# --- Flipper-IRDB (CC0, recent contributions only) -------------------------------------------------------------------

FLIPPER_CATEGORIES = {
    "TVs": "TV", "Projectors": "PROJECTOR", "SoundBars": "AUDIO", "Speakers": "AUDIO", "Audio_and_Video_Receivers": "AUDIO",
    "CD_Players": "AUDIO", "Fans": "FAN", "Cable_Boxes": "SET_TOP_BOX", "DVB-T": "SET_TOP_BOX",
    "Streaming_Devices": "STREAMING_BOX", "Blu-Ray": "DISC_PLAYER", "DVD_Players": "DISC_PLAYER", "LED_Lighting": "LIGHT",
}


def flipper():
    root = WORK / "flipper-irdb"
    changes = subprocess.run(
        ["git", "-C", root, "-c", "core.quotePath=false", "-c", "diff.renameLimit=30000", "diff", "--name-status",
         "--find-renames=40%", "--find-copies=40%", FLIPPER_CC0_COMMIT, "HEAD"],
        check=True, capture_output=True, text=True).stdout
    for line in changes.splitlines():
        # Only files that are new since the licence was adopted: not edits, renames or copies of older ones.
        status, _, name = line.partition("\t")
        parts = pathlib.PurePosixPath(name).parts
        if status != "A" or not name.endswith(".ir") or parts[0] not in FLIPPER_CATEGORIES:
            continue
        stem = pathlib.PurePosixPath(name).stem
        brand = parts[1] if len(parts) > 2 else stem.split("_")[0]
        model = re.sub("^" + re.sub(r"[ _-]+", "[ _-]*", re.escape(brand).replace(r"\ ", " ")) + r"[ _-]*", "", stem, flags=re.I)
        yield {**profile("flipper-irdb", name, FLIPPER_CATEGORIES[parts[0]], brand, model, []),
               "ir": (root / name).read_text(encoding="utf-8", errors="replace")}


# --- irdb (own licence, opt-in) --------------------------------------------------------------------------------------

def irdb_code(protocol, d, s, f):
    p = protocol.strip().upper()
    if p in ("NEC", "NEC1", "NEC2"):
        return ("NEC", d, f) if s < 0 or s == d ^ 0xFF else ("NEC_EXT", d | s << 8, f | (f ^ 0xFF) << 8)
    if p in ("NECX1", "NECX2") and s in (-1, d):
        return "SAMSUNG32", d, f
    if p == "RC5":
        return "RC5", d, f
    if p == "RC6":
        return "RC6", d, f
    if p == "SONY12":
        return "SIRC12", d, f
    if p == "SONY15":
        return "SIRC15", d, f
    if p == "SONY20":
        return "SIRC20", d | s << 5, f
    if p == "PANASONIC" and d & 0xF == 0 and s >= 0:
        return "KASEIKYO", 0x200200 | d & 0xF0 | s & 0xF | (f >> 6) << 24, s >> 4 | (f & 0x3F) << 4
    if p == "JVC":
        return "JVC", d, f
    if p == "SHARP":
        return "SHARP", d, f
    if p == "DENON":
        return "DENON", d, f
    if p == "RCA":  # irdb counts from the most significant bit
        return "RCA", int(f"{d:04b}"[::-1], 2), int(f"{f:08b}"[::-1], 2)
    if p == "PIONEER" and s < 0:
        return "PIONEER", d, f
    return None


IRDB_CATEGORIES = [
    (r"\b(tv|television|hdtv|lcd|plasma)\b(?!.*(tuner|combo))", "TV"), (r"projector", "PROJECTOR"),
    (r"sat|cable|set.?top|stb|dss|dvb|receiver.*sat", "SET_TOP_BOX"), (r"dvd|blu.?ray", "DISC_PLAYER"),
    (r"receiver|amp|audio|sound.?bar|cd|stereo|speaker|tuner", "AUDIO"), (r"\bfan\b", "FAN"),
]


def irdb():
    root = WORK / "irdb" / "codes"
    for path in sorted(root.rglob("*.csv")):
        brand, kind = path.relative_to(root).parts[:2]
        category = next((c for pattern, c in IRDB_CATEGORIES if re.search(pattern, kind.lower())), None)
        if category is None:
            continue
        commands = []
        with path.open(encoding="utf-8", errors="replace", newline="") as handle:
            for row in csv.DictReader(handle):
                try:
                    code = irdb_code(row["protocol"], int(row["device"]), int(row["subdevice"]), int(row["function"]))
                except (TypeError, ValueError, KeyError):
                    continue
                if code:
                    commands.append({"name": row["functionname"], "protocol": code[0], "address": code[1], "command": code[2]})
        model = f"{kind.removeprefix('Unknown_')} ({path.stem})"
        yield profile("irdb", path.relative_to(root.parent), category, brand, model, commands)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--with-irdb", action="store_true",
                        help="include irdb; its licence requires notifying the project first (docs/IR_DATA_SOURCES.md)")
    args = parser.parse_args()

    sources = [smartir, home_assistant, flipper] + ([irdb] if args.with_irdb else [])
    counts = collections.Counter()
    with (WORK / "extracted.jsonl").open("w", encoding="utf-8") as out:
        for source in sources:
            for item in source():
                if item["commands"] or item.get("ir"):
                    counts[item["source"], item["category"]] += 1
                    out.write(json.dumps(item, ensure_ascii=False) + "\n")
    for (source, category), n in sorted(counts.items()):
        print(f"{source:24} {category:14} {n}")


if __name__ == "__main__":
    main()
