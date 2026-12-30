#!/usr/bin/env bash
# Optional Linux test. Run tests/test_local.py --skiko-runtime first.
set -eu
cd "$(dirname "$0")/../.."
: "${JAVA_HOME:?Set JAVA_HOME}"
host=${1:?path to host}
skiko=${2:?path to native runtime jar}
pkg=${3:-build/classes/java/main:build/classes/kotlin/saltUi:plugin}
cp="build/tests:$pkg:$host:$skiko"
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
gcc -I"$JAVA_HOME/include" -I"$JAVA_HOME/include/linux" -shared -fPIC -o "$work/libtestegl.so" tests/mesa/EglContext.c -l:libEGL.so.1 -l:libGL.so.1
"$JAVA_HOME/bin/javac" --release 21 -cp "$cp" -d "$work" tests/mesa/*.java
if [ "${ORIGINAL:-false}" = true ]; then
 # Only the routing fixture is needed by the new test. All renderer,
 # transition, graphics layer and image classes come from the original package.
 mkdir -p "$work/aux/io/github/tigerjx95/spwcdprobe"
 cp build/classes/java/main/io/github/tigerjx95/spwcdprobe/ClosedCoverPass*.class "$work/aux/io/github/tigerjx95/spwcdprobe/"
 cp="$cp:$work/aux"
fi
for test in ClosedCoverRasterTest CaseOpenGLControls; do
 if [ "$test" = CaseOpenGLControls ] && [ "${COVERS_ONLY:-false}" = true ]; then continue; fi
 EGL_PLATFORM=surfaceless LIBGL_ALWAYS_SOFTWARE=1 LP_NUM_THREADS=3 "$JAVA_HOME/bin/java" -ea -XX:-UsePerfData -Dtest.large="${LARGE:-false}" -Dtest.parentLayer="${NESTED:-false}" -Dtest.rc38="${ORIGINAL:-false}" -Dtest.egl="$work/libtestegl.so" --enable-native-access=ALL-UNNAMED -Djava.awt.headless=true -cp "$work:$cp" EglContext "io.github.tigerjx95.spwcdprobe.$test"
done
