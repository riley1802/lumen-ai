#!/usr/bin/env bash
# Reassembles the Garden Lab v0.1.0 debug APK from its split chunks and
# verifies the resulting file against the known sha256.
#
# Usage: ./reassemble.sh
set -euo pipefail

cd "$(dirname "$0")"

EXPECTED_SHA="4b5dc57a2f19ecd203115710df4ac08ac316d2d4847ac00111252ff54964c8c1"
OUT="app-debug.apk"

echo "Reassembling $OUT from chunks..."
cat app-debug.apk.part00 app-debug.apk.part01 > "$OUT"

echo "Verifying chunk checksums..."
sha256sum -c chunks.sha256

echo "Verifying reassembled APK sha256..."
actual=$(sha256sum "$OUT" | cut -d' ' -f1)
if [ "$actual" != "$EXPECTED_SHA" ]; then
  echo "ERROR: sha256 mismatch" >&2
  echo "  expected: $EXPECTED_SHA" >&2
  echo "  got:      $actual" >&2
  exit 1
fi

size=$(wc -c < "$OUT")
echo
echo "OK: $OUT ($size bytes)"
echo "sha256: $actual"
echo
echo "Install with: adb install $OUT"
