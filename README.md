# TailAlert — Solana long-tail price alerts (Seeker Mobile)

TailAlert is a native Android app for Solana Seeker / Android phones that
watches the long tail of the Solana ecosystem for you. It ranks 80 small/mid-cap
Solana-ecosystem coins by their 24h move, lets you set on-device price alerts
(±3% / ±5% / ±10% / ±20% in 24h), and fires a phone notification when an alert
threshold is crossed. Your Solana wallet connects through Seeker Connect
(Mobile Wallet Adapter) so you can prove ownership by signing a message —
TailAlert never asks for a seed phrase and never moves funds.

Built for the Superteam **Long Tail** hackathon (Seeker Mobile Apps track)
with CoinGecko data. Started from the official Solana Mobile template
(`kotlin-compose-minimal`: Kotlin + Jetpack Compose + Seeker Connect).

## Screenshots

| Movers | Alerts | Wallet |
| --- | --- | --- |
| ![Movers](docs/screenshots/movers.png) | ![Alerts](docs/screenshots/alerts.png) | ![Wallet](docs/screenshots/wallet.png) |

## Install

Download the APK from the [latest GitHub release](https://github.com/tehojah89/long-tail-seeker-alerts/releases)
and install it on a Seeker or any Android phone (minSdk 26), or build it
yourself below. For the wallet flow without a real wallet, use the Solana
Mobile **Fake Wallet** app / devnet.

## Build from source

Requirements: JDK 21, Android SDK platform 37 + build-tools 37.

```bash
git clone https://github.com/tehojah89/long-tail-seeker-alerts
cd long-tail-seeker-alerts
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

No API key is needed to build or run the app. See `.env.example` for the
optional snapshot-refresh key (build-time only, never shipped in the APK).

## How CoinGecko API is used

CoinGecko data is the core of TailAlert:

- **Bundled snapshot** — `app/src/main/assets/coins.json` is a real CoinGecko
  snapshot fetched at build time from
  `GET /api/v3/coins/markets?vs_currency=usd&category=solana-ecosystem`
  (price, 24h/7d change, market cap, volume, rank), filtered to the long tail
  (market cap $1M–$750M, 24h volume ≥ $50k, top 80). The app works fully
  offline from this snapshot, and the snapshot date is shown in the UI.
  Regenerate it with `scripts/fetch_snapshot.py` (key read from stdin/env,
  never committed).
- **Keyless live refresh** — the Refresh button calls CoinGecko's public
  `GET /api/v3/coins/markets?ids=…&price_change_percentage=24h,7d` endpoint.
  **No API key ships in the APK**; if the public endpoint is rate-limited,
  the app falls back to the bundled snapshot and says so.
- **Alerts** are evaluated on-device against this CoinGecko data.
- Attribution ("Data: CoinGecko") is shown in the app footer and in every
  alert notification.

## How Solana Mobile is used

- Started from the official Solana Mobile template via
  `npx solana-mobile create` (`kotlin-compose-minimal`).
- **Seeker Connect** (Mobile Wallet Adapter) for wallet connect + sign-message
  on devnet: `SeekerConnectButton`, `SeekerConnectDialogs`, authorization
  cached in SharedPreferences. Works with Seeker's built-in wallet and with
  Fake Wallet for testing.
- Native Kotlin + Jetpack Compose UI, Android notifications for price alerts —
  a phone-native experience, not a wrapped web app.

## Project layout

- `app/src/main/java/com/long_tail_seeker_alerts/MainActivity.kt` — Compose UI
  (Movers / Alerts / Wallet tabs), alert store, notifications
- `app/src/main/java/com/long_tail_seeker_alerts/CoinData.kt` — CoinGecko
  snapshot loader + keyless live refresh
- `app/src/main/java/com/long_tail_seeker_alerts/MainViewModel.kt` — Seeker
  Connect wallet flow
- `app/src/main/assets/coins.json` — bundled CoinGecko snapshot
- `scripts/fetch_snapshot.py` — regenerate the snapshot

## License

MIT
