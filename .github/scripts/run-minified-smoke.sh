#!/usr/bin/env bash
# Runs on the disposable CI emulator. Both builds use the same package and a local HTTPS fixture.
set -euo pipefail
out=emulator/minified-smoke
run_smoke() {
  python3 -I .github/scripts/minified-smoke.py run \
    --apk-dir "$1/app/build/outputs/apk/smoke" \
    --certs-dir "$RUNNER_TEMP/smoke-fixture" --out "$2"
}
if [[ ${COMPARE_MOTION:-false} == true ]]; then
  run_smoke motion-reference "$out/main"
  # Discard only the signed-in synthetic reference account and its offline snapshot.
  adb uninstall com.cboyxd.gitlab.smoke
fi
run_smoke . "$out"
