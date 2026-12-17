#!/usr/bin/env bash
# Run only on the Windows build machine (MSYS2 UCRT64).
set -euo pipefail
export PATH=/ucrt64/bin:/usr/bin
# Use the installed compiler when available; install only in CI otherwise.
if ! command -v gcc >/dev/null || ! command -v make >/dev/null || ! command -v nasm >/dev/null; then
  pacman -Sy --noconfirm --needed mingw-w64-ucrt-x86_64-gcc mingw-w64-ucrt-x86_64-nasm make diffutils
fi
cd "$(cygpath -u "$1")"
tar -xf ffmpeg-7.1.6.tar.xz
cd ffmpeg-7.1.6
./configure --target-os=mingw32 --arch=x86_64 --cc=gcc --disable-autodetect \
  --disable-gpl --disable-nonfree --disable-version3 --disable-network \
  --disable-doc --disable-debug --disable-ffplay --disable-ffprobe --disable-avdevice \
  --disable-shared --enable-static --extra-ldflags=-static \
  --disable-everything --enable-ffmpeg --enable-protocol=file,pipe \
  --enable-demuxer=mp3,wav,flac,ogg,mov,aac,matroska,asf,aiff \
  --enable-decoder=mp3,mp3float,pcm_s16le,pcm_s16be,pcm_s24le,pcm_s24be,pcm_s32le,pcm_s32be,pcm_u8,pcm_f32le,pcm_f64le,flac,vorbis,opus,aac,alac,wmav1,wmav2 \
  --enable-parser=mpegaudio,aac,flac,opus,vorbis \
  --enable-encoder=pcm_s16le --enable-muxer=wav \
  --enable-filter=atempo,aresample,aformat,anull,atrim,asetpts
make -j"$(nproc)" ffmpeg.exe
