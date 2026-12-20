# Brow — Custom Firefox Android Browser

Built with **Mozilla GeckoView** (Firefox engine), **Kotlin**, and **Jetpack Compose** for Samsung Android (`arm64-v8a`).

## Features
- **Firefox GeckoView Engine** with Strict Enhanced Tracking Protection.
- **Built-in Cloudflare WARP VPN + Strict Kill Switch**: App-scoped WireGuard tunnel (`com.wireguard.android:tunnel`) with automatic Cloudflare WARP registration (plus custom WireGuard config import). Pages will not load unless WARP is connected.
- **Built-in Ad & Tracker Blocker**: Bundled GeckoView WebExtension blocking ad/tracker/popunder domains + cosmetic CSS ad hiding.
- **Video & HLS (`.m3u8`) Downloader**: Sniffs direct video streams and HLS playlists (with headers/cookies), lets you pick HLS stream quality, downloads segments concurrently (including AES-128 decryption), and saves straight to `Movies/Brow`.
- **Site Icon Dashboard → Saved Links List**: Main menu displays a grid of your saved sites; tapping a site opens all saved links under that site with their titles.
- **Site-Separated Tab Management**: Open tabs are automatically grouped by site domain with per-site bulk close.
- **OTA Live Updates (Consistent Signing)**: Every push to `main` builds a consistently signed release APK via GitHub Actions and publishes a GitHub Release so the app updates itself in-place with zero signature mismatch.