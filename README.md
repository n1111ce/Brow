# Brow — Privacy-First Android Video Browser & Studio

Built with **Mozilla GeckoView**, **Kotlin**, **Jetpack Compose**, and **Media3** for Android (`arm64-v8a`).

## Core Experience
- **Privacy by Default**: Built-in Cloudflare WARP VPN (WireGuard + isolated MASQUE HTTP/3 & HTTP/2 fallback), Strict Kill Switch, Bluetooth Safe Browsing Lock, Enhanced Tracking Protection, Ad & Popup Blocking (plus optional uBlock Origin & AdGuard), and zero third-party favicon leaks.
- **Effortless Video Browsing & Capture**: Automatic stream/HLS/DASH sniffing, floating resizable Media3 popup player, Chrome Video Mode for strict hosts, and 1-tap saving directly into collections with sticky trim/mute/rotate defaults.
- **Collections & Video Studio**: Organize saved clips into collections, sort/shuffle/reorder, trim/mute/rotate individually or in batch, preview with live aspect-ratio framing, and export combined MP4 videos via Media3 Transformer.
- **Shortcuts, Lists & Site-Grouped Tabs**: Drag-to-reorder site dashboard, per-site link lists, site-grouped tab switcher, and LAN-only Local Wi-Fi Auto-Sync (QR pairing, zero cloud).
- **In-App Delta OTA Updates**: Every push to `main` builds a consistently signed release APK and BSDIFF delta patch via GitHub Actions.

## UI Architecture
- `ui/theme/` — Carbon-Obsidian OLED design tokens, WCAG-AA typography, shapes, spacing.
- `ui/components/` — Shared primitives (`BrowButtons`, `BrowChips`, `BrowDialogs`, `BrowSheets`, `BrowFeedback`, `BrowMediaPrimitives`, `MediaThumbnails` with LRU bitmap cache, `BrowFormatters`).
- `ui/media/` — Shared collection & export components (`PlaylistGridCard`, `MediaControls`, `ClipMetadataEditors`, `PlaylistDialogs` + unified `CombinedExportSheet`).
- `ui/browser/`, `ui/dashboard/`, `ui/downloader/`, `ui/studio/`, `ui/settings/` — Feature-scoped screens & hosts keeping root recomposition minimal.