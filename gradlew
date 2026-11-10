#!/bin/sh
# Portable source-only bootstrap: use locally installed Gradle if present, otherwise download Gradle 8.9.
set -eu
if command -v gradle >/dev/null 2>&1; then exec gradle "$@"; fi
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
LOCAL="$ROOT/.gradle-local"
if [ ! -x "$LOCAL/gradle-8.9/bin/gradle" ]; then
  mkdir -p "$LOCAL"
  if command -v curl >/dev/null 2>&1; then
    curl -fL --retry 2 -o "$LOCAL/gradle.zip" "https://services.gradle.org/distributions/gradle-8.9-bin.zip"
  else
    echo "Install Gradle 8.9 or curl to bootstrap" >&2; exit 1
  fi
  unzip -q -o "$LOCAL/gradle.zip" -d "$LOCAL"
  rm -f "$LOCAL/gradle.zip"
fi
exec "$LOCAL/gradle-8.9/bin/gradle" "$@"
