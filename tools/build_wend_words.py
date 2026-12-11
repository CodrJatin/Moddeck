"""Builds app/src/main/assets/wend/words.txt from an extracted SCOWL release.

Usage: python tools/build_wend_words.py <scowl>/final app/src/main/assets/wend/words.txt

Keeps lowercase a-z words of 3-15 letters (Wend boards go up to 8x8, with words of 11+ letters) from the english, american and british word
lists at SCOWL levels 10-80 (10 = most common, 80 = rare; 95 is mostly junk). Each word
is tagged with the lowest level it appears at, used to rank answers by commonness.
"""
import os
import re
import sys

source, target = sys.argv[1], sys.argv[2]
level = {}
for name in os.listdir(source):
    m = re.match(r"^(english|american|british)-words\.(\d+)$", name)
    if not m or int(m.group(2)) > 80:
        continue
    with open(os.path.join(source, name), encoding="latin-1") as f:
        for word in f:
            word = word.strip()
            if re.fullmatch(r"[a-z]{3,15}", word):
                level[word] = min(level.get(word, 99), int(m.group(2)))

with open(target, "w", encoding="ascii", newline="\n") as out:
    out.write("# SCOWL 2020.12.07 word list, see SCOWL-LICENSE.txt.\n")
    out.write("# '@N' starts commonness level N (10 = most common); one word per line follows.\n")
    for lv in sorted(set(level.values())):
        out.write(f"@{lv}\n")
        out.writelines(w + "\n" for w in sorted(w for w, l in level.items() if l == lv))
print(len(level), "words")
