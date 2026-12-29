#!/usr/bin/env bash
# Builds, checks and publishes the version in app/build.gradle.kts as a GitHub release.
# The app finds updates through the update.json attached to the latest release.
# Usage: tools/release.sh ["Release notes"]
set -euo pipefail
cd "$(dirname "$0")/.."

name=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' app/build.gradle.kts)
code=$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' app/build.gradle.kts)
minsdk=$(sed -n 's/.*minSdk = \([0-9]*\).*/\1/p' app/build.gradle.kts)
[[ "$name" =~ ^[0-9]+(\.[0-9]+){1,3}$ && -n "$code" && -n "$minsdk" ]] || { echo "Can't read the version"; exit 1; }

[[ -f keystore.properties ]] || { echo "keystore.properties is missing: the APK would be unsigned"; exit 1; }
[[ -z "$(git status --porcelain)" ]] || { echo "Commit your changes first"; exit 1; }
git fetch -q origin main
[[ "$(git rev-parse HEAD)" == "$(git rev-parse origin/main)" ]] || { echo "Push main first"; exit 1; }
if gh release view "v$name" >/dev/null 2>&1; then echo "v$name is already published: raise versionCode and versionName"; exit 1; fi

./gradlew --quiet testDebugUnitTest assembleRelease

out=build/release
rm -rf "$out" && mkdir -p "$out"
apk="$out/patro-$name.apk"
cp app/build/outputs/apk/release/app-release.apk "$apk"
printf '{"versionCode":%s,"versionName":"%s","minSdk":%s,"size":%s,"sha256":"%s"}\n' \
  "$code" "$name" "$minsdk" "$(stat -c %s "$apk")" "$(sha256sum "$apk" | cut -d' ' -f1)" > "$out/update.json"
cat "$out/update.json"

gh release create "v$name" "$apk" "$out/update.json" --target "$(git rev-parse HEAD)" --latest \
  --title "Patro $name" --notes "${1:-Patro $name}"
