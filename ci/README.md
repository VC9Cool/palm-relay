# Release checks

The observed test environment was an isolated AOSP Android 13 x86_64 emulator at 1080 × 2160, with the official Fake Wallet and no real wallet, credentials, deposits or webcam. These checks do not establish compatibility with a physical Seeker, its hardware wallet, retail lighting or every wallet provider.

## Independent checks

- Node 24, `npm test`. Eleven server cases cover fixed input, prices, missing and invalid data, expiry, concurrent requests, failures and credential cutoff. These tests use local fixtures.
- [Baseline](public-proof.txt). The initial app connected and returned the original 34-byte sample message and a 64-byte signature. [The standalone Node verifier](verify-baseline.mjs) checks Ed25519 and rejects a changed message. This test preceded product development.
- [Recorded ticket](quote.txt). The displayed QR was extracted from both the [upright screen](../screens/07-signed.png) and the buyer-facing rotation. Both contained the same bytes. [The second verifier](verify-ticket.mjs) checks that signature and rejects an altered price. This public artifact has expired. The app also checks canonical encoding, time and price agreement.
- `./gradlew :app:testDebugUnitTest` ran six JVM tests covering atomic-unit rounding, canonical messages, tampering, expiry, future times, the 1% boundary and input validation. Three additional debug instrumentation tests covered the server response, mint metadata and bitmap input.

## Android release path

Run only on a fresh disposable AVD with the exact [Fake Wallet version](../README.md#try-it). The UI test drives wallet dialogs automatically. Never run it on a personal device. The example uses a POSIX shell. Replace the serial with your own isolated emulator and use the published signed APK for the domain check.

```sh
export ANDROID_SERIAL=emulator-5554
adb install fakewallet-v1-debug.apk
adb install PalmRelay-v1.0.0.apk
./gradlew :driver:assembleDebug :driver:assembleDebugAndroidTest
adb install -t driver/build/outputs/apk/debug/driver-debug.apk
adb install -t driver/build/outputs/apk/androidTest/debug/driver-debug-androidTest.apk
adb shell am instrument -w -e isolated PalmQa33 -e class 'io.vc9.palmrelay.CounterTest#quote' io.vc9.palmrelay.driver.test/androidx.test.runner.AndroidJUnitRunner
```

The separate [UI Automator driver](../driver/src/androidTest/java/io/vc9/palmrelay/CounterTest.kt) leaves the release APK untouched. It checks the emulator hardware and Fake Wallet APK digest before acting. The connected run on the signed release showed **Verification successful**, authorized one message, displayed the code, turned it around, read the bitmap and checked the new price. A live market can move more than 1%. The test expects a small move, reachable price service and successful mainnet RPC.

Use the same command with `#decline` after a successful connection to exercise the refusal dialog. A decline returns to review without creating a new ticket. Use `#forget` to disconnect in the test instance. For `#oldPhoto` launch the test AVD with an old signed QR centrally framed in the emulated rear camera via `-camera-back imagefile:<absolute-test-image-path>` and grant the app camera permission on that AVD. The captured result showed a valid signature alongside **Quote expired**.

The app requests no transfer. Only the test host is allowed to operate the disposable test wallet during QA. The release APK includes no UI automation.
