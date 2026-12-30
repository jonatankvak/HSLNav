#!/usr/bin/env bash
set -euo pipefail

# Runs instrumented tests on the active Android emulator and captures logcat on failure.
# Kept as a standalone script because reactivecircus/android-emulator-runner executes
# each line of its `script:` input in a separate `/usr/bin/sh -c` invocation.

adb logcat -c

set +e
./gradlew connectedDebugAndroidTest --stacktrace \
  -Dorg.gradle.jvmargs="-Xmx4g -XX:MaxMetaspaceSize=1024m -XX:+UseParallelGC -Dfile.encoding=UTF-8"
status=$?
set -e

if [[ $status -ne 0 ]]; then
  mkdir -p build/reports/emulator
  adb logcat -d > build/reports/emulator/logcat.txt || true
fi

exit $status
