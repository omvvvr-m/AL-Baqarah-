#!/usr/bin/env bash
# Downloads the Madani Mushaf pages 2-49 and Mishary Alafasy's recitation of
# Surat Al-Baqarah, then joins the verses of each page into one looping MP3.
# Runs on GitHub's build server; nothing is needed on your own computer.
set -euo pipefail

ASSETS=app/src/main/assets
WORK=build_work
mkdir -p "$ASSETS/pages" "$ASSETS/audio" "$WORK"

AUDIO_URL=https://everyayah.com/data/Alafasy_64kbps
IMAGE_URL=https://android.quran.com/data/width_1024

# First verse on each page, starting with page 2 (must match PageData.java).
STARTS=(1 6 17 25 30 38 49 58 62 70
        77 84 89 94 102 106 113 120 127 135
        142 146 154 164 170 177 182 187 191 197
        203 211 216 220 225 231 234 238 246 249
        253 257 260 265 270 275 282 283)

download() {
  curl -fsSL --retry 6 --retry-delay 3 --retry-all-errors -o "$2" "$1"
}

for i in "${!STARTS[@]}"; do
  page=$((i + 2))
  p3=$(printf '%03d' "$page")
  start=${STARTS[$i]}
  if (( i + 1 < ${#STARTS[@]} )); then end=$(( STARTS[i + 1] - 1 )); else end=286; fi
  echo "Page $page: verses $start-$end"

  download "$IMAGE_URL/page$p3.png" "$ASSETS/pages/page$p3.png"

  list="$WORK/list$p3.txt"
  : > "$list"
  if (( page == 2 )); then
    # Bismillah before the first verse, as it appears on the page
    [ -f "$WORK/001001.mp3" ] || download "$AUDIO_URL/001001.mp3" "$WORK/001001.mp3"
    echo "file '001001.mp3'" >> "$list"
  fi
  for (( a = start; a <= end; a++ )); do
    f=$(printf '002%03d.mp3' "$a")
    [ -f "$WORK/$f" ] || download "$AUDIO_URL/$f" "$WORK/$f"
    echo "file '$f'" >> "$list"
  done

  ffmpeg -hide_banner -loglevel error -y -f concat -safe 0 -i "$list" \
    -map 0:a -c:a libmp3lame -b:a 64k -ar 44100 "$ASSETS/audio/page$p3.mp3"
done

echo "Pages: $(ls "$ASSETS/pages" | wc -l), audio files: $(ls "$ASSETS/audio" | wc -l)"
du -sh "$ASSETS"
