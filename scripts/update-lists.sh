#!/usr/bin/env bash
# Refreshes the filter lists that come with the app. Run it before a release.
# Keeps only the date and the rules that the app uses, like FilterLists.kt does.
set -euo pipefail
cd "$(dirname "$0")/../adblock/src/main/assets/filters"
for name in easylist easyprivacy; do
    curl -fsS --compressed "https://easylist.to/easylist/$name.txt" -o "$name.new"
    grep -E '^! Version: ' "$name.new" > "$name.txt"
    grep -vE '^!|^\[|#\?#|#\$#|#%#|#@\?#|#@\$#|##\+js|##\^|^.{0,2}$' "$name.new" >> "$name.txt"
    rm "$name.new"
    wc -l "$name.txt"
done
