#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-../android-sdk}}"
PLATFORM="$SDK/platforms/android-35/android.jar"
[[ -f "$PLATFORM" ]] || PLATFORM="$SDK/android-35/android.jar"
mkdir -p out/test
SOURCES="app/src/main/java/com/viora/files/StorageUnits.java tests/StorageUnitsTest.java app/src/main/java/com/viora/files/FileOps.java app/src/main/java/com/viora/files/TrashStore.java app/src/main/java/com/viora/files/DuplicateFinder.java tests/FileOpsTest.java tests/TrashStoreTest.java tests/DuplicateFinderTest.java tests/DuplicateCacheTest.java tests/ArchiveRoundTripTest.java"
if command -v javac >/dev/null; then javac -cp "$PLATFORM" -d out/test $SOURCES; else java -jar "$SDK/ecj.jar" -1.8 -nowarn -cp "$PLATFORM" -d out/test $SOURCES; fi
for CLASS in StorageUnitsTest FileOpsTest TrashStoreTest DuplicateFinderTest DuplicateCacheTest ArchiveRoundTripTest; do java -cp "out/test:$PLATFORM" "com.viora.files.$CLASS"; done
