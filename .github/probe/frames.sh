#!/usr/bin/env bash
# Temporary: launcher and app-info frames of three builds of the app.
set -euo pipefail
api="$1"
mkdir -p frames
adb wait-for-device
adb shell svc power stayon true
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true
sleep 20
read -r w h < <(adb shell wm size | tr -d '\r' | sed -n 's/.*: \([0-9]*\)x\([0-9]*\)/\1 \2/p' | tail -1)

shot() { sleep 4; adb exec-out screencap -p > "frames/$1.png"; }

themes="light"
[[ "$api" -lt 29 ]] || themes="light dark"
for build in 1-pre 2-ember 3-restored; do
  adb uninstall com.cboyxd.gitlab >/dev/null 2>&1 || true
  adb logcat -c || true
  adb install -g apk/$build/*.apk
  for theme in $themes; do
    if [[ "$api" -ge 29 ]]; then
      night=no
      [[ "$theme" != dark ]] || night=yes
      adb shell cmd uimode night "$night"
    fi
    adb shell input keyevent KEYCODE_HOME
    sleep 3
    adb shell input swipe $((w / 2)) $((h * 3 / 4)) $((w / 2)) $((h / 6)) 250
    sleep 2
    shot "api$api-$build-$theme-swipe"
    if [[ "$api" -lt 26 ]]; then
      # Launcher3 on Android 7 opens all apps from the middle dock button.
      adb shell input keyevent KEYCODE_HOME
      sleep 3
      adb shell input tap $((w / 2)) $((h * 84 / 100))
      shot "api$api-$build-$theme-allapps"
    fi
    adb shell input keyevent KEYCODE_HOME
    adb shell am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:com.cboyxd.gitlab
    shot "api$api-$build-$theme-appinfo"
    adb shell am force-stop com.android.settings
  done
  adb logcat -d | grep -iE 'com.cboyxd.gitlab|webp|decode|resource' | grep -iE 'fail|error|exception|unable' > "frames/api$api-$build-icon-errors.txt" || true
done
