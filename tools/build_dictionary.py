"""Builds the English assets from the MIT-licensed symspellpy frequency lists.

    pip download --no-deps symspellpy && unzip symspellpy-*.whl -d sym
    python3 tools/build_dictionary.py sym/symspellpy app/src/main/assets/dict
"""
import math
import pathlib
import sys

src, out = map(pathlib.Path, sys.argv[1:3])

# The source gives every contraction the same low count, so rank them here (0..255 log scale).
CONTRACTIONS = {
    "i'm": 215, "don't": 215, "it's": 213, "can't": 205, "that's": 208, "i'll": 205, "i've": 205, "you're": 208,
    "didn't": 205, "doesn't": 202, "won't": 200, "isn't": 200, "i'd": 200, "we're": 200, "they're": 200, "let's": 200,
    "he's": 200, "she's": 198, "wasn't": 198, "what's": 200, "there's": 200, "you'll": 198, "we'll": 196, "couldn't": 196,
    "wouldn't": 196, "shouldn't": 192, "haven't": 194, "hasn't": 190, "aren't": 192, "you've": 196, "we've": 196,
    "they've": 188, "they'll": 188, "you'd": 188, "he'll": 184, "she'll": 184, "weren't": 188, "who's": 190,
    "where's": 186, "how's": 186, "hadn't": 180, "ain't": 178, "it'll": 180, "here's": 192,
}
# Words the web counts miss or badly under-rate.
EXTRA = {"hello": 205, "ok": 200, "okay": 195, "whatsapp": 190, "upi": 165, "bengaluru": 170, "kannada": 170, "hindi": 170, "selfie": 160,
         "emoji": 165, "wifi": 180, "iphone": 180, "android": 180, "youtube": 185, "instagram": 180, "hey": 195, "gonna": 180,
         "lol": 180, "haha": 175, "yeah": 195, "tomorrow": 200, "tonight": 195}
SINGLE = {"a", "i"}
# Bare forms that are almost always a missed apostrophe.
DROP = {"im", "dont", "cant", "didnt", "doesnt", "isnt", "wasnt", "ive", "thats", "youre", "wouldnt", "couldnt", "teh"}

raw = {}
for line in (src / "frequency_dictionary_en_82_765.txt").read_text(encoding="utf-8-sig").splitlines():
    word, count = line.rsplit(" ", 1)
    if not all(c.isascii() and (c.isalpha() or c == "'") for c in word): continue
    if len(word) == 1 and word not in SINGLE or word in DROP: continue
    raw[word] = int(count)
top = math.log(max(raw.values()))
rank = {w: max(1, round(255 * math.log(max(c, 2)) / top)) for w, c in raw.items()}
for w in list(rank):
    if "'" in w: rank[w] = 120
rank.update(CONTRACTIONS); rank.update(EXTRA)
(out / "en_words.txt").write_text("".join(f"{w}\t{rank[w]}\n" for w in sorted(rank)), encoding="utf-8")

pairs = {}
for line in (src / "frequency_bigramdictionary_en_243_342.txt").read_text(encoding="utf-8-sig").splitlines():
    a, b, count = line.split(" ")
    if a in rank and b in rank: pairs.setdefault(a, []).append((int(count), b))
with open(out / "en_next.txt", "w", encoding="utf-8") as f:
    for a in sorted(pairs):
        f.write(a + "\t" + " ".join(b for _, b in sorted(pairs[a], reverse=True)[:12]) + "\n")
print(len(rank), "words,", len(pairs), "words with predictions")
