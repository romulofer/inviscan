#!/usr/bin/env bash
# Baixa os binários android (arm64) do release do InviScan para jniLibs/ e confere o sha256
# contra util/ToolManifest.kt. Uso: tool/fetch_android_tools.sh
set -euo pipefail
cd "$(dirname "$0")/.."
manifest=composeApp/src/commonMain/kotlin/io/github/romulofer/inviscan/util/ToolManifest.kt
out=composeApp/src/androidMain/jniLibs/arm64-v8a
repo=romulofer/inviscan
tag=$(grep 'ANDROID_HOST_TAG =' "$manifest" | sed 's/.*"\(.*\)"/\1/')
mkdir -p "$out"
for tool in subfinder assetfinder ffuf httprobe httpx; do
  url="https://github.com/$repo/releases/download/$tag/$tool-android-arm64"
  curl -fL --retry 3 -o "$out/lib$tool.so" "$url"
  got=$(sha256sum "$out/lib$tool.so" | cut -d' ' -f1)
  grep -q "$got" "$manifest" || { echo "sha256 diferente do manifesto: $tool ($got)" >&2; rm -f "$out/lib$tool.so"; exit 1; }
  chmod +x "$out/lib$tool.so"
  echo "ok $tool"
done
