#!/usr/bin/env bash
# Runs inside reactivecircus/android-emulator-runner. The emulator is fresh
# for this job, so system navigation, theme and cutout overlays are test inputs.
set -euo pipefail

out=emulator
mkdir -p "$out"
adb wait-for-device
adb shell svc power stayon true
adb shell input keyevent KEYCODE_WAKEUP
adb shell wm dismiss-keyguard || true

adb install -r -g apk/*.apk
adb install -r apk-test/*.apk
adb logcat -c || true

fail=0
run_instrumentation() {
  local log="$1" expected="$2"
  shift 2
  if ! adb shell am instrument -w "$@" com.cboyxd.gitlab.test/androidx.test.runner.AndroidJUnitRunner | tee "$out/$log.txt" ||
    grep -q 'FAILURES!!!\|INSTRUMENTATION_FAILED\|Process crashed' "$out/$log.txt" ||
    ! grep -Eq "^OK \($expected tests?\)" "$out/$log.txt"; then
    echo "::error::Device checks failed or did not run; see $log.txt in the emulator artifact."
    fail=1
  fi
}

run_instrumentation instrumentation 1 -e class com.cboyxd.gitlab.InstantNotificationsDeviceTest

files=/sdcard/Android/data/com.cboyxd.gitlab/files
adb pull "$files/emulator_notification_shade.png" "$out/" || echo "No shade screenshot was saved."

audit=com.cboyxd.gitlab.UiAuditDeviceTest
portrait="$audit#pipeline_form_clears_navigation_and_ime,$audit#merge_request_footer_clears_navigation,$audit#project_list_foot_clears_navigation,$audit#accessibility_tree_exposes_one_remove_per_account"
landscape="$audit#landscape_cutout_clears_back_and_first_column,$audit#new_project_dialog_stays_reachable_above_the_keyboard_in_landscape"
cutout=com.android.internal.display.cutout.emulation.tall
adb shell settings put secure show_ime_with_hard_keyboard 1
for nav in gesture; do
  overlay=threebutton
  [[ "$nav" != gesture ]] || overlay=gestural
  adb shell cmd overlay enable-exclusive --category "com.android.internal.systemui.navbar.$overlay"
  adb shell cmd overlay list | tr -d '\r' | grep -Fx "[x] com.android.internal.systemui.navbar.$overlay"
  for theme in light; do
    night=no
    [[ "$theme" != dark ]] || night=yes
    adb shell cmd uimode night "$night"
    adb shell cmd overlay disable "$cutout"
    adb shell wm user-rotation lock 0
    run_instrumentation "ui-audit-${nav}-${theme}" 4 \
      -e class "$portrait" -e audit_nav "$nav" -e audit_theme "$theme"

    adb shell cmd overlay enable-exclusive --category "$cutout"
    adb shell wm user-rotation lock 1
    sleep 3
    adb shell wm size | tee "$out/display-${nav}-${theme}.txt"
    adb shell settings get system accelerometer_rotation | tee -a "$out/display-${nav}-${theme}.txt"
    adb shell dumpsys window displays | grep -iE "rotation|orientation|cutout" | head -40 | tee -a "$out/display-${nav}-${theme}.txt"
    run_instrumentation "ui-audit-${nav}-${theme}-cutout" 2 \
      -e class "$landscape" -e audit_nav "$nav" -e audit_theme "$theme"
  done
done

if ! adb pull "$files/ui-audit" "$out/"; then
  echo "::error::Could not collect the UI audit screenshots."
  fail=1
fi
adb logcat -d -v time > "$out/logcat.txt" || true
exit "$fail"
