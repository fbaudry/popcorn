#!/usr/bin/env bash
set -euo pipefail

sdk=$1
out=$2
media3=$3
ffmpeg=$4
ndk="$sdk/ndk/$5"
cmake="$sdk/cmake/$6/bin"
if [[ ! -x "$cmake/cmake" || ! -d "$ndk/toolchains" ]]; then
  echo "Install the Android build tools with sdkmanager 'ndk;$5' 'cmake;$6'" >&2
  exit 1
fi

case "$(uname -s)" in
  Darwin) host=darwin-x86_64 ;;
  Linux) host=linux-x86_64 ;;
  *) echo "Use a macOS or Linux Android build host." >&2; exit 1 ;;
esac

work=$(mktemp -d "${TMPDIR:-/tmp}/popcorn-ffmpeg.XXXXXXXX")
trap 'rm -rf "$work"' EXIT
cd "$work"

# Fetch only the official extension. Check the revision before running its build script.
git clone --quiet --depth=1 --filter=blob:none --no-checkout --branch "$media3" \
  https://github.com/androidx/media.git media
if [[ "$(git -C media rev-parse HEAD)" != 7ce3aa2619b19009e4799319b4dd694a4a7577df ]]; then
  echo "Check the Media3 extension revision when updating Media3." >&2
  exit 1
fi
git -C media checkout HEAD -- LICENSE libraries/decoder_ffmpeg/src/main
module="$work/media/libraries/decoder_ffmpeg/src/main"

curl -fsSL --retry 3 "https://ffmpeg.org/releases/ffmpeg-$ffmpeg.tar.xz" -o ffmpeg.tar.xz
echo 'a231e3d5742c44b1cdaebfb98ad7b6200d12763e0b6db9e1e2c5891f2c083a18  ffmpeg.tar.xz' | shasum -a 256 -c -
tar -xJf ffmpeg.tar.xz
mv "ffmpeg-$ffmpeg" "$module/jni/ffmpeg"

# Media3 maps MPEG layers I, II and III to FFmpeg's decoder named mp3.
cd "$module/jni"
./build_ffmpeg.sh "$module" "$ndk" "$host" 23 mp3
# On case-insensitive filesystems, the release marker shadows libc++'s <version> header.
mv ffmpeg/VERSION "$work/ffmpeg-version"
for abi in armeabi-v7a arm64-v8a x86 x86_64; do
  "$cmake/cmake" -S . -B "$work/$abi" -G Ninja -DCMAKE_MAKE_PROGRAM="$cmake/ninja" \
    -DCMAKE_TOOLCHAIN_FILE="$ndk/build/cmake/android.toolchain.cmake" -DANDROID_ABI="$abi" \
    -DANDROID_PLATFORM=android-23 -DCMAKE_BUILD_TYPE=Release -DANDROID_STL=c++_static
  "$cmake/cmake" --build "$work/$abi"
  mkdir -p "$out/jniLibs/$abi"
  cp "$work/$abi/libffmpegJNI.so" "$out/jniLibs/$abi/"
done

# Exclude ExperimentalFfmpegVideoRenderer so the video pipeline is unchanged.
package=androidx/media3/decoder/ffmpeg
mkdir -p "$out/java/$package" "$out/assets/licenses"
cp "$module/java/$package"/{FfmpegAudioRenderer,FfmpegDecoderException,FfmpegLibrary,package-info}.java "$out/java/$package/"
# The upstream package-private decoder relies on Media3's module-wide opt-in.
sed '/final class FfmpegAudioDecoder/i\
@androidx.media3.common.util.UnstableApi // Popcorn: opt in when compiling outside Media3.
' "$module/java/$package/FfmpegAudioDecoder.java" > "$out/java/$package/FfmpegAudioDecoder.java"
cp "$work/media/LICENSE" "$out/assets/licenses/media3-ffmpeg-Apache-2.0.txt"
cp ffmpeg/COPYING.LGPLv2.1 "$out/assets/licenses/ffmpeg-LGPL-2.1.txt"
