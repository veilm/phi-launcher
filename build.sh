#!/usr/bin/env bash
# Builds and signs the launcher: ./build.sh [--online] [--install]
#
# Gradle and its packages run in android_sandbox (~/sync/go/android_sandbox),
# without this machine's files and, unless --online, without any network.
# --online is only needed after a dependency changed: review the change first.
# The signing key stays outside the sandbox, in ~/.local/share/android-keys.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")"

sandbox=(--offline) gradle=(--offline) install=
for arg; do
	case $arg in
	--online) sandbox=() gradle=() ;;
	--install) install=1 ;;
	*) echo "usage: ./build.sh [--online] [--install]" >&2; exit 2 ;;
	esac
done

keys=~/.local/share/android-keys
tools=/opt/android-sdk/build-tools/35.0.0
unsigned=app/build/outputs/apk/default/release/app-default-release-unsigned.apk
apk=app/build/launcher.apk

rm -f "$unsigned" "$apk"
systemd-run --user --scope -q -p MemoryMax=6G -p CPUWeight=20 \
	android_sandbox "${sandbox[@]}" ./gradlew "${gradle[@]}" --no-daemon --max-workers=4 \
	--console=plain testDefaultDebugUnitTest assembleDefaultRelease
"$tools/apksigner" sign --ks "$keys/launcher.keystore" --ks-pass "file:$keys/launcher.password" \
	--out "$apk" "$unsigned" 2> >(grep -v '^WARNING' >&2)
ls -l "$apk"
if [[ $install ]]; then adb install -r "$apk"; fi
