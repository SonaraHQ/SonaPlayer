# Builds the connector library for every platform. From the root of the repository:
# docker build --output natives-publish/src/main/resources/natives natives
FROM alpine:3.25.1 AS build
RUN apk add --no-cache zig cmake samurai llvm22 openjdk17-jdk util-linux-misc

ADD --checksum=sha256:6ffcb593207be92584df15b32466ed64bbec99109f007c82205f0194572411a1 https://downloads.xiph.org/releases/opus/opus-1.6.1.tar.gz /archives/opus
ADD --checksum=sha256:83e6704730683d004d20e21b8f7f55dcb3383cdf84c0daedf30bde175f774638 https://downloads.xiph.org/releases/ogg/libogg-1.3.6.tar.gz /archives/ogg
ADD --checksum=sha256:0e982409a9c3fc82ee06e08205b1355e5c6aa4c36bca58146ef399621b0ce5ab https://downloads.xiph.org/releases/vorbis/libvorbis-1.3.7.tar.gz /archives/vorbis
ADD --checksum=sha256:3258da280511d24b49d6b08615bbe824d0cacc9842b0e4caf11c52cf2b043893 https://github.com/libsndfile/libsamplerate/releases/download/0.2.2/libsamplerate-0.2.2.tar.xz /archives/samplerate
ADD --checksum=sha256:8538ea8f0f9915e460c106a13e1866a9e13c7ee48c1b67d0b2cf7b4e8159bd1a https://github.com/mstorsjo/fdk-aac/archive/refs/tags/v3.0.0.tar.gz /archives/fdk-aac
ADD --checksum=sha256:e96ff1978a60511fa2e23c06bcd056d81f57e2a11de7d3dcbbaca71975fcb0ad https://www.mpg123.de/download/mpg123-1.34.1.tar.bz2 /archives/mpg123
RUN cd /archives && for name in *; do mkdir -p /src/$name && tar -xf $name -C /src/$name --strip-components=1; done

COPY . /natives
# Zig starts one compiler per core, which runs out of memory on large machines
RUN taskset -c 0-7 xargs -P 3 -I {} sh -c 'sh /natives/build.sh {}' <<'EOF'
linux-x86-64 x86_64-linux-gnu.2.17 Linux x86_64 libconnector.so
win-x86 x86-windows-gnu Windows X86 connector.dll
darwin-aarch64 aarch64-macos.11.0 Darwin arm64 libconnector.dylib
linux-arm arm-linux-gnueabihf.2.17,-mcpu=arm1176jzf_s Linux armv6 libconnector.so -DOPUS_DISABLE_INTRINSICS=ON
win-x86-64 x86_64-windows-gnu Windows AMD64 connector.dll
darwin-x86-64 x86_64-macos.10.14 Darwin x86_64 libconnector.dylib
linux-aarch64 aarch64-linux-gnu.2.17 Linux aarch64 libconnector.so
linux-musl-x86-64 x86_64-linux-musl Linux x86_64 libconnector.so
linux-musl-aarch64 aarch64-linux-musl Linux aarch64 libconnector.so
linux-x86 x86-linux-gnu.2.17 Linux i686 libconnector.so
linux-aarch32 arm-linux-gnueabi.2.17 Linux armv7 libconnector.so -DOPUS_DISABLE_INTRINSICS=ON
EOF
RUN cp -r /out/linux-arm /out/linux-armhf \
	&& mkdir /out/darwin \
	&& llvm22-lipo -create -output /out/darwin/libconnector.dylib /out/darwin-*/libconnector.dylib \
	&& rm -r /out/darwin-* /out/win-*/*.lib

FROM scratch
COPY --from=build /out /
