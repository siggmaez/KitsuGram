#!/usr/bin/env bash
# Downloads prebuilt TDLib binaries from this repo's GitHub Release (see natives/tdlib-release.txt).
# Usage: scripts/fetch-tdlib.sh [jar] [android] [windows]   (needs gh + GH_TOKEN)
set -euo pipefail
cd "$(dirname "$0")/.."
TAG="$(tr -d '[:space:]' < natives/tdlib-release.txt)"
REPO="${GITHUB_REPOSITORY:-siggmaez/KitsuGram}"

get() { # asset, output path
  mkdir -p "$(dirname "$2")"
  gh release download "$TAG" -R "$REPO" -p "$1" -O "$2" --clobber
}

for target in "$@"; do
  case "$target" in
    jar) get tdlib-java.jar core/libs/tdlib-java.jar ;;
    android)
      for abi in arm64-v8a armeabi-v7a x86_64; do
        get "libtdjni-$abi.so" "androidApp/src/main/jniLibs/$abi/libtdjni.so"
      done ;;
    windows) get tdjni-windows-x64.dll desktopApp/resources/windows-x64/tdjni.dll ;;
    *) echo "unknown target: $target" >&2; exit 1 ;;
  esac
done
echo "TDLib ($TAG) fetched: $*"
