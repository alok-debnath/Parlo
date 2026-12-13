#!/bin/sh
# Checks that the play build has no recorder code. R8 renames classes, so the dex alone can't prove
# it; the mapping file lists every class kept under its original name. The full build's mapping is
# checked too, so the check fails loudly if the names ever change. Run after both release builds.

recorder='^io\.github\.alokdebnath\.parlo\.(core\.adb|core\.recorder|recorder\.daemon|feature\.recorder)\.'
mapping=app/build/outputs/mapping

for build in fullRelease playRelease; do
    test -s "$mapping/$build/mapping.txt" || { echo "Missing R8 mapping for $build" >&2; exit 1; }
done
if ! grep -q -E "$recorder" "$mapping/fullRelease/mapping.txt"; then
    echo "The full build has no recorder classes in its mapping; update the pattern in check-flavors.sh" >&2
    exit 1
fi
if grep -q -E "$recorder|^rikka\.shizuku\." "$mapping/playRelease/mapping.txt"; then
    echo "The play build contains recorder code" >&2
    exit 1
fi
