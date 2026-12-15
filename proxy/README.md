# Host the shared board

The APK uses the [deployed board](https://palm-relay.carelessfish.chatgpt.site/api/board). No setup is needed for judging. The code in [board.mjs](board.mjs) is the same module deployed by the public service.

For a separate deployment, provision a D1 database bound as `DB`, apply [cache.sql](cache.sql), then route `GET /api/board` to the module. The handler is compatible with a Workers runtime. A minimal entry point beside `board.mjs` looks like this.

```js
import { serve } from './board.mjs'
export default {
  fetch(request, env) {
    return serve(request, env.DB, env.COINGECKO_PRO_KEY)
  }
}
```

Take the binding name from [the example](../.env.example). Leave it unset for the public API, which can be rate limited. A deployment using a sponsored CoinGecko Pro key needs a server-side secret binding, never a build variable or a value in the Android project. The code stops using sponsored credentials at 00:00 UTC on 1 January 2027. Remove expired credentials from the hosting service. Confirm a 200 with a recent `asOf` and at least one valid price row. A 503 means no fresh board is available. Wait for the next attempt window. The rate cache contains one shared market snapshot and an attempt timestamp.

For a new app identity, change the package ID and `ORIGIN` in your fork. Sign the aligned APK with your own Android release keystore. Keep it outside the repository. Publish [the icon](palm.png) at `/palm.png` and adapt [the Android asset link](assetlinks.json) at `/.well-known/assetlinks.json` to match your package and public signing-certificate fingerprint. Serve both over HTTPS. Check with `apksigner verify --verbose --print-certs <apk>` and compare the certificate digest. The public example only identifies the original Palm Relay release.

The server observes a single uniform price request. [Data powered by CoinGecko](https://www.coingecko.com/en/api).
