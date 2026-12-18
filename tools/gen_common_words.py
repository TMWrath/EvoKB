#!/usr/bin/env python3
"""
Generate app/src/main/assets/common_english_words.txt

Produces a FREQUENCY-RANKED, dictionary-validated English word list used by
DriftKey/EvoKB for suggestion priming AND autocorrect target ranking. Words are
ordered by descending real-world frequency (most common first), so the IME loader
(which reads this file first) gives common words top suggestion + autocorrect rank.

Data sources (both freely redistributable):
  1. Frequency order : Peter Norvig's count_1w.txt unigram counts
                        (https://norvig.com/ngrams/count_1w.txt)
  2. Validity filter : the system English wordlists at
                        /usr/share/dict/american-english and british-english
                        (Debian `wamerican` / `wbritish`, public domain / SCOWL)

Every emitted word must appear in the validity dictionary, so no junk/noise tokens
leak in. A small EXTRA_VALID set adds modern tech terms and Tyler-personal vocab the
older system dictionary lacks; PRIORITY pins a few of those to the front.

Usage:
    python3 tools/gen_common_words.py > app/src/main/assets/common_english_words.txt

The asset loader in DriftKeyIME filters each line to [a-z] and drops results shorter
than 2 or longer than 18 characters, so comment lines (starting with #) become empty
strings and are silently ignored.
"""

import os
import sys
import urllib.request

MIN_LEN, MAX_LEN = 2, 18

FREQ_URL = "https://norvig.com/ngrams/count_1w.txt"
FREQ_CACHE = "/tmp/count_1w.txt"
DICTS = [
    "/usr/share/dict/american-english",
    "/usr/share/dict/british-english",
]

# Modern/tech + Tyler-personal vocabulary the 2005-era system dictionary omits.
EXTRA_VALID = {
    "aphelion", "wrath", "evokb", "driftkey", "goth",
    "autocorrect", "clipboard", "emoji", "app", "apps", "login", "logout",
    "username", "online", "offline", "wifi", "bluetooth", "smartphone",
    "website", "email", "blog", "selfie", "podcast", "playlist", "streaming",
    "download", "upload", "wallpaper", "screenshot", "notification",
    "notifications", "gigabyte", "megabyte", "cyberpunk", "android", "iphone",
    "ipad", "laptop", "desktop", "crypto", "biometric", "spotify", "youtube",
    "internet", "keyboard", "texting", "unfollow", "retweet", "hashtag",
}

# Force these to the front of the list (loaded as highest priority) when they are
# absent from the frequency corpus.
PRIORITY = [
    "aphelion", "wrath", "evokb", "driftkey", "goth", "keyboard", "autocorrect",
    "clipboard", "emoji", "android", "cyberpunk", "wallpaper", "screenshot",
]

HEADER = [
    "# common_english_words.txt",
    "# Frequency-ranked, dictionary-validated English suggestion/autocorrect priming list.",
    "# Order = descending real-world frequency (most common first). The IME loader reads",
    "# this file FIRST so common words win suggestion + autocorrect ranking.",
    "# Regenerate with: python3 tools/gen_common_words.py > app/src/main/assets/common_english_words.txt",
    "# Comment lines (#) are filtered to empty by the loader and safely ignored.",
]


def load_freq():
    if not os.path.exists(FREQ_CACHE):
        urllib.request.urlretrieve(FREQ_URL, FREQ_CACHE)
    out = []
    with open(FREQ_CACHE) as f:
        for line in f:
            parts = line.split()
            if len(parts) == 2:
                w = parts[0].lower()
                if w.isalpha() and MIN_LEN <= len(w) <= MAX_LEN:
                    out.append(w)
    return out


def load_valid():
    valid = set()
    for d in DICTS:
        if not os.path.exists(d):
            sys.stderr.write(f"warning: missing dictionary {d}\n")
            continue
        with open(d, encoding="latin-1") as f:
            for line in f:
                w = line.strip().lower()
                if w.isalpha() and MIN_LEN <= len(w) <= MAX_LEN:
                    valid.add(w)
    valid |= EXTRA_VALID
    return valid


def main():
    freq = load_freq()
    valid = load_valid()

    ranked = [w for w in freq if w in valid]
    # de-dupe, preserve frequency order
    seen = set()
    ranked = [w for w in ranked if not (w in seen or seen.add(w))]

    present = set(ranked)
    prepend = [w for w in PRIORITY if w not in present]
    ranked = prepend + ranked
    seen = set()
    ranked = [w for w in ranked if not (w in seen or seen.add(w))]

    sys.stdout.write("\n".join(HEADER) + "\n")
    sys.stdout.write("\n".join(ranked) + "\n")
    sys.stderr.write(f"generated {len(ranked)} frequency-ranked words\n")


if __name__ == "__main__":
    main()
