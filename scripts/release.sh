#!/bin/sh
# Neue Version veröffentlichen: scripts/release.sh 0.3.0 "Was ist neu"
set -e
cd "$(dirname "$0")/.."
V="$1"; TEXT="$2"
[ -n "$V" ] && [ -n "$TEXT" ] || { echo "Nutzung: $0 <version> <text>" >&2; exit 1; }
sed -i "s/^APP_VERSION=.*/APP_VERSION=$V/" gradle.properties
APK=app/build/outputs/apk/release/app-release.apk
rm -f "$APK"
GRADLE_USER_HOME="${GRADLE_USER_HOME:-$HOME/Dev/.gradle}" ./gradlew --no-daemon --max-workers=2 -q testDebugUnitTest assembleRelease
mkdir -p releases; cp "$APK" "releases/VisualDeathTank-$V.apk"
git add -A; git diff --cached --quiet || git commit -qm "Version $V: $TEXT"
git push -q origin HEAD
gh release create "v$V" "releases/VisualDeathTank-$V.apk" --title "Visual Death Tank $V" --notes "$TEXT"

# Versionsliste auf vd-downloads aktualisieren (die Programme lesen sie statt der GitHub-API)
sh "$HOME/Dev/visual-death/tools/versionen-veroeffentlichen.sh" || echo "Hinweis: Versionsliste nicht aktualisiert (sh ~/Dev/visual-death/tools/versionen-veroeffentlichen.sh nachholen)" >&2
