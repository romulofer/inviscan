#!/usr/bin/env bash
# Assina o APK neste computador e o coloca no rascunho de release criado pelo workflow, com o sha256 em SHA256SUMS.txt.
# Uso: tool/add_apk_to_release.sh <tag> <arquivo .properties com storeFile, storePassword, keyAlias e keyPassword>
# Depois: gh release edit <tag> --draft=false --latest
set -euo pipefail

tag=${1:?tag}
properties=$(realpath "${2:?arquivo .properties}")
cd "$(dirname "$0")/.."
export GH_REPO=${GH_REPO:-romulofer/inviscan}

property() { sed -n "s/^$1=//p" "$properties" | tr -d '\r\n'; }
version=$(sed -n 's/^val appVersion = "\(.*\)"$/\1/p' composeApp/build.gradle.kts)
[ "$tag" = "v$version" ] || { echo "tag $tag, appVersion $version" >&2; exit 1; }
git diff --quiet HEAD || { echo "há alterações fora do commit" >&2; exit 1; }
# O APK precisa sair do mesmo código que os instaladores.
[ "$(gh api "repos/$GH_REPO/commits/$tag" --jq .commit.tree.sha)" = "$(git rev-parse 'HEAD^{tree}')" ] ||
  { echo "o código local não é o da tag $tag" >&2; exit 1; }
[ "$(gh release view "$tag" --json isDraft --jq .isDraft)" = true ] || { echo "$tag não é um rascunho" >&2; exit 1; }

tool/fetch_android_tools.sh
INVISCAN_KEYSTORE=$(property storeFile) INVISCAN_KEYSTORE_PASSWORD=$(property storePassword) \
INVISCAN_KEY_ALIAS=$(property keyAlias) INVISCAN_KEY_PASSWORD=$(property keyPassword) \
  ./gradlew :composeApp:assembleRelease

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
apk="InviScan-$version-Android-arm64.apk"
cp composeApp/build/outputs/apk/release/composeApp-release.apk "$work/$apk"
gh release download "$tag" --pattern SHA256SUMS.txt --dir "$work"
cd "$work"
sed -i "/  $apk\$/d" SHA256SUMS.txt
sha256sum "$apk" >> SHA256SUMS.txt
cd - > /dev/null
gh release upload "$tag" "$work/$apk" "$work/SHA256SUMS.txt" --clobber
