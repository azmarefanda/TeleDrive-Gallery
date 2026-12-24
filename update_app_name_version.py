#!/usr/bin/env python3
from pathlib import Path
import re

root = Path(".")

# 1. Update AndroidManifest.xml label
for manifest in root.rglob("AndroidManifest.xml"):
    txt = manifest.read_text(encoding="utf-8")
    new_txt = txt.replace('android:label="Gallery"', 'android:label="TeleDrive Gallery"')
    if new_txt != txt:
        manifest.write_text(new_txt, encoding="utf-8")
        print(f"Updated label in {manifest}")

# 2. Update strings.xml app_name
for sxml in root.rglob("strings.xml"):
    txt = sxml.read_text(encoding="utf-8")
    new_txt = re.sub(
        r'(<string\s+name="app_name"[^>]*>)\s*Gallery\s*(</string>)',
        r'\1TeleDrive Gallery\2',
        txt
    )
    if new_txt != txt:
        sxml.write_text(new_txt, encoding="utf-8")
        print(f"Updated app_name in {sxml}")

# 3. Update versionName 1.8.2 -> 1.8.3 (and increment versionCode if found)
for gradle in list(root.rglob("build.gradle.kts")) + list(root.rglob("build.gradle")):
    txt = gradle.read_text(encoding="utf-8")
    new_txt = txt.replace('"1.8.2"', '"1.8.3"').replace("'1.8.2'", "'1.8.3'")
    if new_txt != txt:
        m = re.search(r'(versionCode\s*[= ]\s*)(\d+)', new_txt)
        if m:
            old_code = int(m.group(2))
            new_txt = new_txt[:m.start(2)] + str(old_code + 1) + new_txt[m.end(2):]
            print(f"Updated versionCode {old_code} -> {old_code + 1} in {gradle}")
        gradle.write_text(new_txt, encoding="utf-8")
        print(f"Updated versionName 1.8.2 -> 1.8.3 in {gradle}")
