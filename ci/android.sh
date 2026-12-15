#!/usr/bin/env bash
# The runner is disposable. This script has no access to a personal device or wallet.
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_OS:-}" == Linux ]]
export JAVA_HOME="$JAVA_HOME_21_X64"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$PATH"
export ANDROID_AVD_HOME="$RUNNER_TEMP/avd"
mkdir -p "$ANDROID_AVD_HOME" test-results
export ANDROID_SERIAL=emulator-5554

echo '76805e32c009c0cf0dd5d206bddc9fb22ea42e84db904b764f3047de095493f3  gradle/wrapper/gradle-wrapper.jar' | sha256sum -c -
curl --fail --location --retry 2 --silent --show-error --proto '=https' \
  'https://github.com/solana-mobile/mobile-wallet-adapter/releases/download/%40solana-mobile/wallet-standard-mobile%400.7.2/fakewallet-v1-debug.apk' -o "$RUNNER_TEMP/fake.apk"
printf 'fef985bb36a33b1952504b6be3c7c8b16acc61deeed6dcd151f9d72f5685d150  %s\n' "$RUNNER_TEMP/fake.apk" | sha256sum -c -
image='system-images;android-35;google_apis;x86_64'
sdkmanager --install 'emulator' "$image" > "$RUNNER_TEMP/sdk.log" 2>&1 &
sdk=$!
./gradlew --no-daemon --console=plain --max-workers=2 :app:testDebugUnitTest :app:assembleDebug
wait "$sdk" || { tail -c 800 "$RUNNER_TEMP/sdk.log"; exit 1; }
echo no | avdmanager create avd -n palm -k "$image" -d pixel_6
# Run only this emulator as the runner user in its VM's KVM group.
launch=()
if [[ ! -w /dev/kvm ]]; then
  launch=(sudo -n -u "$(id -un)" -g kvm env HOME="$HOME" ANDROID_HOME="$ANDROID_HOME" ANDROID_AVD_HOME="$ANDROID_AVD_HOME")
fi
"${launch[@]}" "$ANDROID_HOME/emulator/emulator" -avd palm -port 5554 -accel on -no-window -no-boot-anim -no-snapshot \
  -no-audio -gpu swiftshader_indirect -memory 3072 -cores 2 -camera-back none \
  -camera-front none -no-metrics >"$RUNNER_TEMP/emulator.log" 2>&1 &
emu=$!
trap 'kill "$emu" 2>/dev/null || true' EXIT
adb start-server
for i in {1..110}; do
  kill -0 "$emu" 2>/dev/null || { tail -c 1400 "$RUNNER_TEMP/emulator.log"; exit 1; }
  if [[ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; then break; fi
  sleep 2
done
[[ "$(adb shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]
adb shell input keyevent 82
adb shell wm size 1080x2160
adb shell wm density 420
adb install -t "$RUNNER_TEMP/fake.apk"
apk=app/build/outputs/apk/debug/app-debug.apk
adb install -t "$apk"
sha256sum "$apk" > test-results/apk-sha256.txt
python3 ci/wallet_test.py
