#!/usr/bin/env bash
# Gradle 8.8 を取得して PATH に追加する (GitHub Actions 用)。
# gradlew は services.gradle.org から取得するが、転送先がタイムアウトすることがあるので、
# 同じ配布物をミラーからも取得できるようにしてある。どこから取得しても公式の SHA-256 で検証する。
set -euo pipefail

GRADLE_VERSION=8.8
SHA256=a4b4158601f8636cdeeab09bd76afb640030bb5b144aafe261a5e8af027dc612
DEST="$HOME/gradle-dist"
mkdir -p "$DEST"

for url in \
  "https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip" \
  "https://downloads.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip" \
  "https://mirrors.cloud.tencent.com/gradle/gradle-$GRADLE_VERSION-bin.zip" \
  "https://mirrors.huaweicloud.com/gradle/gradle-$GRADLE_VERSION-bin.zip"; do
  for attempt in 1 2; do
    echo "Trying $url (attempt $attempt)"
    if curl -fsSL --connect-timeout 20 --max-time 300 -o "$DEST/gradle.zip" "$url" \
        && echo "$SHA256  $DEST/gradle.zip" | sha256sum -c -; then
      unzip -q "$DEST/gradle.zip" -d "$DEST"
      echo "$DEST/gradle-$GRADLE_VERSION/bin" >> "$GITHUB_PATH"
      exit 0
    fi
    sleep 10
  done
done

echo "Could not download Gradle $GRADLE_VERSION from any mirror"
exit 1
