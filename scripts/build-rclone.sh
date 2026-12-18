#!/usr/bin/env bash
# Builds the rclone program for Android and puts it where the app packages it:
#   build/rclone-out/rclone-<abi>   (+ a .sha256 file next to each)
# These are NOT packaged in the APK: the workflow publishes them as release assets and the app downloads
# the one for the phone when you choose to use cloud storage.
# Same method as Round Sync (https://github.com/newhinton/Round-Sync): rclone is cross-compiled with
# the Android NDK's clang. Needs Go (1.23+) and the Android NDK (ANDROID_NDK_HOME).
set -euo pipefail

RCLONE_VERSION="${RCLONE_VERSION:-1.68.0}"
API="${ANDROID_API:-26}"
ABIS="${ABIS:-arm64-v8a armeabi-v7a}"

NDK="${ANDROID_NDK_HOME:-${ANDROID_NDK_LATEST_HOME:-${ANDROID_NDK_ROOT:-}}}"
if [ -z "$NDK" ] || [ ! -d "$NDK" ]; then
  echo "Android NDK not found. Set ANDROID_NDK_HOME." >&2
  exit 1
fi
TOOLS="$NDK/toolchains/llvm/prebuilt/linux-x86_64/bin"

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="$ROOT/build/rclone-src"
export GOPATH="$ROOT/build/gopath"
mkdir -p "$WORK"
cd "$WORK"

# a throwaway module, only to fetch one exact rclone version
[ -f go.mod ] || go mod init rclone
echo "Fetching rclone v$RCLONE_VERSION"
go get "github.com/rclone/rclone@v$RCLONE_VERSION"

for abi in $ABIS; do
  case "$abi" in
    arm64-v8a)   export GOARCH=arm64; unset GOARM; CC="$TOOLS/aarch64-linux-android${API}-clang" ;;
    armeabi-v7a) export GOARCH=arm; export GOARM=7; CC="$TOOLS/armv7a-linux-androideabi${API}-clang" ;;
    x86_64)      export GOARCH=amd64; unset GOARM; CC="$TOOLS/x86_64-linux-android${API}-clang" ;;
    x86)         export GOARCH=386; unset GOARM; CC="$TOOLS/i686-linux-android${API}-clang" ;;
    *) echo "unknown ABI $abi" >&2; exit 1 ;;
  esac
  out="$ROOT/build/rclone-out/rclone-$abi"
  mkdir -p "$(dirname "$out")"
  echo "Building rclone for $abi"
  GOOS=android CGO_ENABLED=1 CC="$CC" CC_FOR_TARGET="$CC" \
  CGO_LDFLAGS="-fuse-ld=lld -Wl,--hash-style=both -s" \
  go build -tags 'android noselfupdate' -trimpath \
    -ldflags "-s -w -buildid= -X github.com/rclone/rclone/fs.Version=${RCLONE_VERSION}-danbooru" \
    -o "$out" github.com/rclone/rclone
  ls -l "$out"
  (cd "$(dirname "$out")" && sha256sum "rclone-$abi" | cut -d" " -f1 > "rclone-$abi.sha256")
done
