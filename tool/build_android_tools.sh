#!/usr/bin/env bash
# Cross-compila as ferramentas Go (arm64) como bibliotecas nativas do APK.
#
# No Android 10+ não é possível executar binários gravados em storage do app
# (W^X/SELinux). A saída aceita é empacotar os executáveis como `lib*.so` em
# jniLibs: o instalador os extrai para `nativeLibraryDir`, que é executável e
# somente-leitura. Por isso o nome `lib<tool>.so` (exigido pelo empacotador) e
# a resolução via nativeLibraryDir em ``Binaries.androidBundledPath` (util/Binaries.kt)`.
#
# gowitness fica de fora: depende de Chrome headless, indisponível no Android. nuclei e naabu são
# só para desktop (ver `androidUnsupportedTools`).
#
# Requisitos: go, NDK (aarch64-linux-android<API>-clang).
# Uso: tool/build_android_tools.sh
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT="$REPO_ROOT/composeApp/src/androidMain/jniLibs/arm64-v8a"
API=24  # deve casar com minSdk de composeApp/build.gradle.kts

# Localiza o NDK (ANDROID_NDK_HOME, ANDROID_SDK_ROOT/ndk/* ou ~/Android/Sdk). Prefere o mais novo: antes
# do 28, os binários saem alinhados a 4 KB e não abrem em aparelhos com páginas de 16 KB.
find_ndk_cc() {
  local candidates=()
  [ -n "${ANDROID_NDK_HOME:-}" ] && candidates+=("$ANDROID_NDK_HOME")
  for base in "${ANDROID_SDK_ROOT:-}" "${ANDROID_HOME:-}" "$HOME/Android/Sdk"; do
    [ -d "$base/ndk" ] && while read -r d; do candidates+=("$d"); done < <(printf '%s\n' "$base"/ndk/* | sort -rV)
  done
  for ndk in "${candidates[@]}"; do
    local cc="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android${API}-clang"
    [ -x "$cc" ] && { echo "$cc"; return 0; }
  done
  echo "NDK não encontrado (defina ANDROID_NDK_HOME)" >&2
  return 1
}

CC="$(find_ndk_cc)"
echo "NDK CC: $CC"
mkdir -p "$OUT"

# Versão do Go fixada: outra muda o sha256 dos binários.
export GOOS=android GOARCH=arm64 CGO_ENABLED=1 CC GOTOOLCHAIN=go1.27.5
GPBIN="$(go env GOPATH)/bin/android_arm64"

# out_name <- bin_name (nome produzido por `go install`) de module@versão
# (mesmas versões fixadas em util/ToolManifest.kt)
# -trimpath: sem ele, o binário publicado leva os caminhos da pasta pessoal de quem compilou.
build() {
  local out_name="$1" bin_name="$2" module="$3"
  echo ">> $out_name ($module)"
  go install -trimpath -ldflags '-s -w' "$module"
  cp "$GPBIN/$bin_name" "$OUT/$out_name"
}

build libsubfinder.so   subfinder   github.com/projectdiscovery/subfinder/v2/cmd/subfinder@v2.17.0
build libffuf.so        ffuf        github.com/ffuf/ffuf/v2@v2.3.0
build libassetfinder.so assetfinder github.com/tomnomnom/assetfinder@v0.1.1
build libhttprobe.so    httprobe    github.com/tomnomnom/httprobe@7e8abdb4096ab224f21616478b699b4dfda9d409
build libhttpx.so       httpx       github.com/projectdiscovery/httpx/cmd/httpx@v1.13.1

echo "=== jniLibs ==="
ls -la "$OUT"
