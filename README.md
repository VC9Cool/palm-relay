# Palm Relay

A print seller asks HK$88. A buyer wants to check the price in SKR. Palm Relay gives both people a short-lived signed quote they can read across a market table. The seller can turn the ticket toward the buyer without handing over the phone. The buyer can check the signature and compare it with a new price without a wallet.

**[Download the signed Android APK](https://github.com/VC9Cool/palm-relay/releases/download/v1.0.0/PalmRelay-v1.0.0.apk)** · [Release and checksums](https://github.com/VC9Cool/palm-relay/releases/tag/v1.0.0) · [Project page](https://palm-relay.carelessfish.chatgpt.site/)

| Set a price | Review | Turn the ticket | Check the quote |
| --- | --- | --- | --- |
| ![HK$88 for one print in SKR](screens/02-price.png) | ![Quote before signing and finalized mint check](screens/05-review.png) | ![Signed ticket and fingerprint](screens/07-signed.png) | ![Verified signature and a 0.032 percent difference](screens/09-checked.png) |

[Data powered by CoinGecko](https://www.coingecko.com/en/api). These are actual emulator captures. The example quote has expired. The addresses are from a disposable Fake Wallet.

## Try it

Use Android 8 or newer, automatic time, and an internet connection. For judging, use a clean Android 13 emulator with only Solana Mobile’s [official Fake Wallet](https://github.com/solana-mobile/mobile-wallet-adapter/releases/download/%40solana-mobile/wallet-standard-mobile%400.7.2/fakewallet-v1-debug.apk) and Palm Relay. Never enter a recovery phrase or deposit funds. No API key is needed to use the APK.

1. Install Fake Wallet first, then Palm Relay. If using ADB, select your test emulator explicitly with `adb -s <emulator-serial> install <file.apk>` for each file.
2. In **Sell**, tap the item to rename it or keep **Market print**. Pick **HKD**, **SKR**, then enter **88**. **Connect wallet** opens Fake Wallet. Confirm the app name and origin and choose **Authorize**.
3. **Review quote** freezes the item, amounts, rate, time, seller and random ID. **Sign quote** asks the wallet to sign one public message. Confirm in the test wallet. Choose **Face the buyer** to rotate the ticket.
4. On a second phone choose **Check → Open camera**. Or choose **Open QR image** to read a saved code. On one emulator, **Turn back → Check on this phone** decodes the actual QR bitmap, verifies it, and requests a market comparison.
5. Compare the fingerprint on both phones and the full address in the review and check screens. Only use a fresh quote from someone you recognize. A signature shows control of a key. It cannot establish the seller’s identity, prevent copying during the time window or prove settlement. The app never requests a transaction.

**Release SHA-256** `07503b38ac43e381b5f4a32e24943aab8878a6f138c7c820c98926fa492cf77d`

**Fake Wallet SHA-256** `fef985bb36a33b1952504b6be3c7c8b16acc61deeed6dcd151f9d72f5685d150`

## How Coingecko API is used

The [shared price board](https://palm-relay.carelessfish.chatgpt.site/api/board) requests [Simple Price](https://docs.coingecko.com/reference/simple-price) for `solana` and `seeker`, in USD, HKD, JPY and EUR. The [server](proxy/board.mjs) requests full precision and the last update time, converts prices to integer billionths of a fiat unit and rejects missing or old observations. One fixed-row database lease allows at most one upstream attempt per 40 seconds across clients. There is no user-controlled upstream query. Only the server can read the optional sponsored credential.

Android divides the sticker price by the rate and rounds up to the smallest token unit. It rejects board timestamps more than 60 seconds old and prices over 180 seconds old. The quote expires after at most 120 seconds. The buyer compares the **signed token amount × current rate** with the original sticker price. A difference above 1% in either direction, an old quote, a bad device clock or a missing price each gets a separate warning. This is a reference price. It does not model fees, order size or swap execution.

In the recorded run, HK$88 at HK$0.065079143 per SKR became 1,352.199737 SKR. At the next observation the same tokens were worth HK$88.03, up 0.032%. Anyone can [check that exact signed message](ci/quote.txt) independently with `node ci/verify-ticket.mjs ci/quote.txt` using Node 24. Altering the price breaks verification.

## How Solana Mobile is used

This is native Kotlin and Jetpack Compose. [Seeker Connect 0.2.0](app/src/main/java/io/vc9/palmrelay/MainViewModel.kt) uses Mobile Wallet Adapter on `solana:mainnet` to connect and sign. The [release signing certificate](https://palm-relay.carelessfish.chatgpt.site/.well-known/assetlinks.json) binds the public origin to `io.vc9.palmrelay`. **Forget** disconnects the cached authorization. [Quote.kt](app/src/main/java/io/vc9/palmrelay/Quote.kt) reconstructs the exact message and verifies the Ed25519 signature locally. The app has no transfer or order path.

For SKR, [Market.kt](app/src/main/java/io/vc9/palmrelay/Market.kt) checks the pinned mint `SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3` via a finalized `getTokenSupply` request on Solana mainnet. The response must confirm six decimals. If the RPC is unavailable, use SOL or retry later. SOL uses nine decimals. The price service and RPC receive no item, wallet address, signature, image or QR contents from the app. Camera access is optional and requested when you open the scanner. Anyone who sees a QR can read its contents.

## Build and verify

Use JDK 21, Android SDK Platform 37, Build Tools 36.0.0, platform tools and Node 24. Point `ANDROID_HOME` to the SDK and `JAVA_HOME` to the JDK. On Windows use `gradlew.bat`. No Node dependencies or Android secrets are required.

```sh
git clone https://github.com/VC9Cool/palm-relay.git
cd palm-relay
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease
npm test
```

Install `app/build/outputs/apk/debug/app-debug.apk` for local development. Local builds use a different certificate and Fake Wallet can show an unverified origin. The APK above is the signed release. Release builds from source are unsigned. For your own deployment follow [the server and signing notes](proxy/README.md). The [test notes](ci/README.md) include the isolated Android checks, negative cases and independent proofs.

## Project history

Built from scratch on 15 December 2026 for the [Long Tail Seeker Mobile Apps track](https://superteam.fun/earn/listing/long-tail-seeker-mobile-apps-with-coingecko-data/). The [scaffold](https://github.com/VC9Cool/palm-relay/tree/ac51ce0c992556feb97fe0e1e0e796c1ec1b0f53) came first. We connected and signed the unmodified example with Fake Wallet **before writing any product features**. The [baseline verification](https://github.com/VC9Cool/palm-relay/tree/8f91c86e864c9fffc0bb3a18a657524e5af1e421/ci) and public test signature remain reproducible. The counter, pricing backend, mainnet mint check, message format, scanner, quote checker, design and release testing are new. Development and narration used AI assistance.

```sh
npx solana-mobile@latest create palm-relay --template kotlin-compose-minimal --skip-install --skip-init --skip-git --pm npm
```

The scaffold came from CLI 0.7.0 on December 15, 2026. The 41 files generated by the CLI were checked byte for byte against [Solana Mobile Templates at 44efac7](https://github.com/solana-mobile/templates/tree/44efac78c3391a896c84e4521917995bc7f057cf/mobile/kotlin-compose-minimal). The upstream template is distributed under [Apache 2.0](LICENSE). The wrapper JAR matches [Gradle's published checksum](https://gradle.org/release-checksums/) for 9.1.0. The distribution URL and checksum select 9.7.1 as configured by the template.

See the [Apache 2.0 license](LICENSE) and [font license](app/src/main/assets/SpaceGrotesk-OFL.txt).
