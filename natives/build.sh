set -e
name=$1 target=$2 system=$3 processor=$4 file=$5
shift 5
# Zig hangs when builds that run at the same time share a cache
export ZIG_GLOBAL_CACHE_DIR=/tmp/zig-$name ZIG_LOCAL_CACHE_DIR=/tmp/zig-$name
build=/tmp/$name
jni=/usr/lib/jvm/java-17-openjdk/include
[ $system = Windows ] && platform=/natives/connector/win || platform=$jni/linux
flags="-fvisibility=hidden -ffunction-sections -fdata-sections -DOPUS_EXPORT="

cmake -G Ninja -S /natives -B $build -DSOURCES=/src -DJNI_INCLUDE="$platform;$jni" -DCMAKE_BUILD_TYPE=Release -DCMAKE_POSITION_INDEPENDENT_CODE=ON \
	-DCMAKE_SYSTEM_NAME=$system -DCMAKE_SYSTEM_PROCESSOR=$processor -DCMAKE_POLICY_VERSION_MINIMUM=3.5 -DBUILD_SHARED_LIBS=OFF -DBUILD_PROGRAMS=OFF -DBUILD_LIBOUT123=OFF -DNO_MESSAGES=ON \
	-DCMAKE_C_COMPILER="zig;cc;-target;$(echo $target | tr , ';')" -DCMAKE_CXX_COMPILER="zig;c++;-target;$(echo $target | tr , ';')" -DCMAKE_ASM_COMPILER="zig;cc;-target;$(echo $target | tr , ';')" \
	-DCMAKE_AR=/usr/bin/llvm22-ar -DCMAKE_RANLIB=/usr/bin/llvm22-ranlib -DCMAKE_C_FLAGS="$flags" -DCMAKE_CXX_FLAGS="$flags -fno-exceptions -fno-rtti -nostdlib++ -Wno-date-time" "$@" > $build.log
cmake --build $build --target libraries -j 2 >> $build.log

objects=$(find $build/CMakeFiles/connector.dir -name '*.o*')
libraries=$(find $build -name '*.a' | grep -E 'lib(opus|vorbis|ogg|samplerate|fdk-aac|mpg123)\.a')
case $system in
	Windows) options="-Wl,--gc-sections -lshlwapi" ;;
	Darwin) options="-Wl,-dead_strip" ;;
	Linux) options="-Wl,--gc-sections -Wl,-Bsymbolic -lm" ;;
esac
if [ $name = win-x86 ]; then
	# 32-bit Java looks for these names with a leading underscore, which Zig leaves out
	exports=$build/exports.def
	(echo EXPORTS; llvm22-nm --defined-only $objects | sed -nE 's/.* T _?(Java_.*)/  _\1=\1/p') > $exports
fi
mkdir -p /out/$name
zig cc -target $(echo $target | tr , ' ') -shared -s -o /out/$name/$file $objects $libraries $libraries $options $exports
echo "$name done"
