#!/usr/bin/env bash
set -euo pipefail
name=vosk-model-small-fr-0.22
archive=app/build/$name.zip
dest=app/src/main/assets/model
mkdir -p app/build "$dest"
if [ ! -f "$archive" ]; then
  curl -fLSs --retry 3 "https://alphacephei.com/vosk/models/$name.zip" -o "$archive.part"
  mv "$archive.part" "$archive"
fi
echo "cabf6180e177eb9b3a9a9d43a437bd5e549f3a7d09525e5d69a3fed787be12ad  $archive" | sha256sum -c -
unzip -qo "$archive" -d app/build
cp -R "app/build/$name/." "$dest/"
echo "$name" > "$dest/uuid"
