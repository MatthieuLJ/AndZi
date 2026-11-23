#!/usr/bin/env python3
# -*- coding: utf-8 -*-

"""
Enrich CC-CEDICT SQLite database with character decomposition, component roles,
and etymological details combining MakeMeAHanzi and leonsilicon's CCD (Chinese Character Decomposition).
Creates the `character_decomposition` table in cedict_db and re-compresses app/src/main/res/raw/cedict_db.zip.
"""

import json
import os
import re
import sqlite3
import tempfile
import time
import zipfile

ROOM_IDENTITY_HASH = "cd1cfb00d9b2522f6816d99955e26435"

# Radical variant to base character mapping, with English gloss and standard pronunciation
RADICAL_BASE_MAP = {
    '氵': {'base': '水', 'name': 'water radical (three dots)', 'pinyin': 'shuǐ', 'meaning': 'water'},
    '亻': {'base': '人', 'name': 'standing person radical', 'pinyin': 'rén', 'meaning': 'person, human'},
    '扌': {'base': '手', 'name': 'hand radical', 'pinyin': 'shǒu', 'meaning': 'hand'},
    '忄': {'base': '心', 'name': 'heart radical (vertical)', 'pinyin': 'xīn', 'meaning': 'heart, feeling'},
    '犭': {'base': '犬', 'name': 'dog/beast radical', 'pinyin': 'quǎn', 'meaning': 'animal, dog'},
    '讠': {'base': '言', 'name': 'speech radical', 'pinyin': 'yán', 'meaning': 'speech, words'},
    '钅': {'base': '金', 'name': 'metal radical', 'pinyin': 'jīn', 'meaning': 'metal, gold'},
    '饣': {'base': '食', 'name': 'food radical', 'pinyin': 'shí', 'meaning': 'food, to eat'},
    '阝': {'base': '阜', 'name': 'mound/town radical', 'pinyin': 'fù / yì', 'meaning': 'hill, mound (left) / city, town (right)'},
    '艹': {'base': '草', 'name': 'grass radical', 'pinyin': 'cǎo', 'meaning': 'grass, plants, vegetation'},
    '辶': {'base': '辵', 'name': 'walk/movement radical', 'pinyin': 'chuò', 'meaning': 'walk, movement, distance'},
    '礻': {'base': '示', 'name': 'spirit/altar radical', 'pinyin': 'shì', 'meaning': 'spirit, altar, worship'},
    '衤': {'base': '衣', 'name': 'clothing radical', 'pinyin': 'yī', 'meaning': 'clothing, garment'},
    '灬': {'base': '火', 'name': 'fire radical (four dots)', 'pinyin': 'huǒ', 'meaning': 'fire, heat'},
    '攵': {'base': '攴', 'name': 'tap/strike radical', 'pinyin': 'pū', 'meaning': 'action, tap, strike'},
    '⺮': {'base': '竹', 'name': 'bamboo radical', 'pinyin': 'zhú', 'meaning': 'bamboo'},
    '⺶': {'base': '羊', 'name': 'sheep radical', 'pinyin': 'yáng', 'meaning': 'sheep'},
    '𦍌': {'base': '羊', 'name': 'sheep radical', 'pinyin': 'yáng', 'meaning': 'sheep'},
    '纟': {'base': '糹', 'name': 'silk radical', 'pinyin': 'sī', 'meaning': 'silk, thread'},
    '⺪': {'base': '爿', 'name': 'split wood radical', 'pinyin': 'qiáng', 'meaning': 'split wood'},
    '月': {'base': '肉', 'name': 'flesh radical (肉)', 'pinyin': 'ròu', 'meaning': 'body, flesh, organ'},
    '爫': {'base': '爪', 'name': 'claw radical', 'pinyin': 'zhǎo', 'meaning': 'claw, hand'},
    '⺈': {'base': '刀', 'name': 'knife radical', 'pinyin': 'dāo', 'meaning': 'knife, blade'},
    '刂': {'base': '刀', 'name': 'standing knife radical', 'pinyin': 'dāo', 'meaning': 'knife, blade'},
    '⺊': {'base': '卜', 'name': 'divination radical', 'pinyin': 'bǔ', 'meaning': 'divination, oracle bone'},
    '⺌': {'base': '小', 'name': 'small radical variant', 'pinyin': 'xiǎo', 'meaning': 'small'},
    '屮': {'base': '艸', 'name': 'sprout radical', 'pinyin': 'chè', 'meaning': 'sprout, grass'},
    '巛': {'base': '川', 'name': 'river radical variant', 'pinyin': 'chuān', 'meaning': 'river, stream'},
    '广': {'base': '广', 'name': 'shelter radical', 'pinyin': 'guǎng', 'meaning': 'shelter, building'},
    '廴': {'base': '廴', 'name': 'long stride radical', 'pinyin': 'yǐn', 'meaning': 'long stride, march'},
    '彳': {'base': '彳', 'name': 'step radical', 'pinyin': 'chì', 'meaning': 'step, pace'},
    '疒': {'base': '病', 'name': 'sickness radical', 'pinyin': 'bìng', 'meaning': 'sickness, disease'}
}

IDC_SET = set("⿰⿱⿲⿳⿴⿵⿶⿷⿸⿹⿺⿻")

def clean_definition(defn: str) -> str:
    if not defn:
        return ""
    # Strip leading/trailing semicolons, commas, extra whitespace
    d = defn.strip().strip(";").strip()
    # Take first 2-3 glosses if very long
    parts = [p.strip() for p in d.split(";") if p.strip()]
    return "; ".join(parts[:2]) if parts else d

def parse_pinyin_numbers_to_marks(pinyin_str: str) -> str:
    # Convert simple number pinyin (e.g. ma3 -> mǎ, qing1 -> qīng) if needed,
    # or keep clean string
    return pinyin_str

def extract_top_level_components(decomp_str: str) -> list:
    """Extract top-level components from an IDS string like ⿰日青 or ⿱相心."""
    if not decomp_str:
        return []
    chars = [c for c in decomp_str if c not in IDC_SET and c != "？"]
    return chars

def main():
    root_dir = os.path.abspath(os.path.join(os.path.dirname(__file__), "../.."))
    raw_res_dir = os.path.join(root_dir, "app/src/main/res/raw")
    existing_zip = os.path.join(raw_res_dir, "cedict_db.zip")
    output_zip = os.path.join(raw_res_dir, "cedict_db.zip")

    makeme_path = os.path.join(root_dir, "assets/makemeahanzi/dictionary.txt")
    ccd_path = os.path.join(root_dir, "assets/chinese-characters-decomposition/ccd.json")

    if not os.path.exists(existing_zip):
        raise FileNotFoundError(f"Source database zip not found at {existing_zip}")
    if not os.path.exists(makeme_path):
        raise FileNotFoundError(f"MakeMeAHanzi data not found at {makeme_path}")
    if not os.path.exists(ccd_path):
        raise FileNotFoundError(f"CCD data not found at {ccd_path}")

    t0 = time.time()
    print("Loading MakeMeAHanzi data...")
    makeme_entries = {}
    char_glosses = {}
    char_pinyins = {}

    with open(makeme_path, "r", encoding="utf-8") as f:
        for line in f:
            d = json.loads(line)
            c = d.get("character")
            if not c:
                continue
            makeme_entries[c] = d
            defn = d.get("definition")
            if defn:
                char_glosses[c] = clean_definition(defn)
            pys = d.get("pinyin", [])
            if pys:
                char_pinyins[c] = pys[0]

    print(f"Loaded {len(makeme_entries)} characters from MakeMeAHanzi.")

    print("Loading CCD data from leonsilicon...")
    with open(ccd_path, "r", encoding="utf-8") as f:
        ccd = json.load(f)

    headers = ccd["headers"]
    rows = ccd["rows"]
    comp_idx = headers.index("component")
    type_idx = headers.index("compositionType")
    left_idx = headers.index("leftComponent")
    right_idx = headers.index("rightComponent")

    ccd_entries = {}
    for r in rows:
        ch = r[comp_idx]
        if ch:
            ccd_entries[ch] = {
                "type": r[type_idx],
                "left": r[left_idx],
                "right": r[right_idx]
            }

    print(f"Loaded {len(ccd_entries)} characters from CCD.")

    with tempfile.TemporaryDirectory() as tmpdir:
        extracted_db = os.path.join(tmpdir, "cedict_db")
        print(f"Extracting existing dictionary from {existing_zip}...")
        with zipfile.ZipFile(existing_zip, 'r') as z:
            name = z.namelist()[0]
            with open(extracted_db, 'wb') as f:
                f.write(z.read(name))

        conn = sqlite3.connect(extracted_db)
        cursor = conn.cursor()

        # Build fallback character gloss and pinyin dictionary from CC-CEDICT database
        print("Reading CC-CEDICT definitions for component lookups...")
        cursor.execute("""
            SELECT c.chinese, c.pinyin, e.translation
            FROM cword c
            LEFT JOIN eword e ON e.cword_id = c.cword_id
            WHERE c.length = 1
        """)
        for ch, py, tr in cursor.fetchall():
            if ch not in char_pinyins and py:
                char_pinyins[ch] = py
            if ch not in char_glosses and tr:
                char_glosses[ch] = clean_definition(tr)

        def get_component_info(glyph: str, role: str, hint: str = None) -> dict:
            """Assemble rich metadata for an individual component."""
            rad_meta = RADICAL_BASE_MAP.get(glyph)
            base_char = rad_meta["base"] if rad_meta else None
            
            # Meaning resolution
            meaning = None
            if rad_meta:
                meaning = rad_meta["meaning"]
            elif glyph in char_glosses:
                meaning = char_glosses[glyph]
            elif base_char and base_char in char_glosses:
                meaning = char_glosses[base_char]

            # Pinyin resolution
            pinyin = None
            if rad_meta:
                pinyin = rad_meta["pinyin"]
            elif glyph in char_pinyins:
                pinyin = char_pinyins[glyph]
            elif base_char and base_char in char_pinyins:
                pinyin = char_pinyins[base_char]

            # Custom hint formatting
            comp_hint = hint
            if not comp_hint:
                if role == "phonetic" and pinyin:
                    comp_hint = f"gives sound {pinyin}"
                elif role == "semantic" and meaning:
                    comp_hint = meaning

            return {
                "glyph": glyph,
                "role": role,
                "pinyin": pinyin,
                "meaning": meaning,
                "hint": comp_hint,
                "base_radical": base_char
            }

        # Build consolidated character decomposition records
        all_chars = set(makeme_entries.keys()).union(set(ccd_entries.keys()))
        print(f"Building decomposition table for {len(all_chars)} characters...")

        records = []
        for ch in all_chars:
            mm = makeme_entries.get(ch)
            cc = ccd_entries.get(ch)

            decomp_str = None
            etym_type = "single"
            etym_hint = None
            semantic_char = None
            phonetic_char = None
            components = []

            if mm:
                decomp_str = mm.get("decomposition")
                if decomp_str == "？":
                    decomp_str = None
                etym = mm.get("etymology")
                if etym:
                    etym_type = etym.get("type", "compound")
                    etym_hint = etym.get("hint")
                    semantic_char = etym.get("semantic")
                    phonetic_char = etym.get("phonetic")

            # Fallback to CCD if decomposition is missing or single character
            if not decomp_str and cc:
                c_type = cc["type"]
                left = cc["left"]
                right = cc["right"]
                if left and right:
                    idc_map = {
                        "吅": "⿰", "吕": "⿱", "回": "⿴", "+": "⿻",
                        "冖": "⿱", "咒": "⿱", "弼": "⿲", "品": "⿱"
                    }
                    idc = idc_map.get(c_type, "⿰")
                    decomp_str = f"{idc}{left}{right}"
                elif left and not right:
                    decomp_str = left

            # Build structured components
            if etym_type == "pictophonetic" and (semantic_char or phonetic_char):
                if semantic_char:
                    components.append(get_component_info(semantic_char, "semantic", etym_hint))
                if phonetic_char:
                    p_info = get_component_info(phonetic_char, "phonetic")
                    components.append(p_info)
            elif etym_type == "ideographic":
                raw_comps = extract_top_level_components(decomp_str)
                if not raw_comps and cc and cc.get("left") and cc.get("right"):
                    raw_comps = [cc["left"], cc["right"]]
                for c_glyph in raw_comps:
                    components.append(get_component_info(c_glyph, "ideographic", None))
            elif etym_type == "pictographic":
                components.append(get_component_info(ch, "root", etym_hint or "pictographic character"))
            else:
                # General compound or fallback: show parts as generic components
                raw_comps = extract_top_level_components(decomp_str)
                if not raw_comps and cc and cc.get("left") and cc.get("right"):
                    raw_comps = [cc["left"], cc["right"]]
                if raw_comps:
                    etym_type = "compound" if len(raw_comps) > 1 else "single"
                    for c_glyph in raw_comps:
                        components.append(get_component_info(c_glyph, "component", None))

            records.append((
                ch,
                etym_type,
                etym_hint,
                semantic_char,
                phonetic_char,
                decomp_str,
                json.dumps(components, ensure_ascii=False)
            ))

        print(f"Creating character_decomposition table ({len(records)} entries)...")
        cursor.execute("DROP TABLE IF EXISTS `character_decomposition`;")
        cursor.execute("""
            CREATE TABLE IF NOT EXISTS `character_decomposition` (
                `hanzi` TEXT NOT NULL,
                `type` TEXT NOT NULL,
                `hint` TEXT,
                `semantic` TEXT,
                `phonetic` TEXT,
                `decomposition` TEXT,
                `components` TEXT NOT NULL,
                PRIMARY KEY(`hanzi`)
            );
        """)
        cursor.execute("CREATE INDEX IF NOT EXISTS `index_char_decomp_hanzi` ON `character_decomposition` (`hanzi`);")

        cursor.executemany("""
            INSERT OR REPLACE INTO `character_decomposition`
            (`hanzi`, `type`, `hint`, `semantic`, `phonetic`, `decomposition`, `components`)
            VALUES (?, ?, ?, ?, ?, ?, ?)
        """, records)

        # Update Room master table and user_version to 12
        cursor.execute("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT);")
        cursor.execute(f"INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES(42, '{ROOM_IDENTITY_HASH}');")
        cursor.execute("PRAGMA user_version = 12;")

        conn.commit()
        print("Vacuuming database...")
        cursor.execute("VACUUM;")
        conn.close()

        print(f"Compressing updated database into {output_zip}...")
        with zipfile.ZipFile(output_zip, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as z:
            z.write(extracted_db, arcname="cedict_db")

        out_size = os.path.getsize(output_zip)
        print(f"Done in {time.time() - t0:.2f}s! Successfully created {output_zip} ({out_size:,} bytes).")

if __name__ == "__main__":
    main()
