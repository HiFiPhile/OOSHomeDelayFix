#!/usr/bin/env python3
"""Print README release notes for a tag; fail unless the tag matches versionName."""
import re
import sys
from pathlib import Path

root = Path(__file__).resolve().parents[1]
version = re.search(r'versionName = "([^"]+)"', (root / 'app/build.gradle.kts').read_text())[1]
tag = sys.argv[1]
if tag != 'v' + version:
    sys.exit(f'Tag {tag} does not match versionName {version} (expected v{version})')
number = version.split('-')[0]
match = re.search(rf'^## Changes in {re.escape(number)}\n+(.*?)(?=^## )',
                  (root / 'README.md').read_text(), re.M | re.S)
if not match:
    sys.exit(f'README.md has no "Changes in {number}" section')
print(match[1].strip())
