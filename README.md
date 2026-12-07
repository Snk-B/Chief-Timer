<p align="center">
  <img src="docs/screenshots/chief_timer_icon.webp" alt="Chief Timer App Icon" width="130" style="border-radius: 20%;">
</p>

<h1 align="center">Chief Timer</h1>

<p align="center">
  <b>3D Clash-style companion app, live countdown widgets, and Android 16+ Live Notifications for Clash of Clans.</b><br>
  <i>O assistente 3D definitivo para acompanhar construtores, laboratório, pets e eventos no Clash of Clans — direto na tela inicial e na barra de status.</i>
</p>

<div align="center">

[![Download APK](https://img.shields.io/badge/Download-APK%20v4.2.1-F59E0B?style=for-the-badge&logo=android&logoColor=white)](https://github.com/Snk-B/Chief-Timer/releases/latest)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0+-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com)
[![Town Hall 19](https://img.shields.io/badge/Clash%20of%20Clans-TH19%20Ready-F9A825?style=for-the-badge&logo=supercell&logoColor=white)](#-highlights)
[![Live Notifications](https://img.shields.io/badge/Android%2016+-Live%20Updates%20%2F%20Now%20Bar-FF6D00?style=for-the-badge&logo=android&logoColor=white)](#-live-notifications--samsung-now-bar)
[![4 Themes](https://img.shields.io/badge/Themes-Tavern%203D%20%7C%20Material%20You-6750A4?style=for-the-badge&logo=googlematerial&logoColor=white)](#-themes-app--widgets)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg?style=for-the-badge)](LICENSE)

</div>

---

**Chief Timer** is an open-source Android companion and home-screen widget suite for **Clash of Clans** covering **Home Village (up to TH19)** and **Builder Base 2.0**. Built with a custom **3D Tavern & Chiseled Stone UI**, animated wavy progress bars, an optional **in-game floating import button**, **Android 16+ Live Notifications / Samsung Now Bar**, and full **Material You** & **Material AMOLED** theming.

> 🔒 **Local-First Privacy**: Your village exports, player tags, and upgrade timers never leave your device. Network access is used strictly to fetch game data/HD icons from ClashKing, live Clash event schedules, and optional GitHub app update checks.

---

## ✨ App Overview

<p align="center">
  <img src="docs/screenshots/showcase_app_core.png" alt="Chief Timer Core Screens — Timers, Upgrades List, Road to Max, Bedtime Level Up" width="100%">
</p>

<p align="center">
  <img src="docs/screenshots/showcase_app_more.png" alt="Chief Timer Events & Settings — Clash Events, Settings, Personalization, Support" width="100%">
</p>

---

## 🔥 What Sets Chief Timer Apart

### 🔔 Live Notifications & Samsung Now Bar
Never miss an upgrade finishing in the final stretch. On **Android 16+ / One UI**, Chief Timer promotes an interactive **Live Update** chip directly into the status bar and lock screen / Now Bar during the final minutes of an upgrade, complete with a real-time countdown, progress bar, **Open game**, and **Dismiss alert** actions.

<p align="center">
  <img src="docs/screenshots/showcase_live_notifications.png" alt="Live Status Bar Chip and Live Countdown Notification" width="82%">
</p>

---

### 🎮 In-Game Clash Companion Button
Optionally enable **Clash Companion** (or toggle it from Android Quick Settings) to show a compact floating **Hammer + Clock** button right inside Clash of Clans — letting you export your village JSON and sync Chief Timer with a single tap without leaving the game.

<p align="center">
  <img src="docs/screenshots/showcase_companion_overlay.png" alt="In-Game Clash Companion Floating Import Button" width="88%">
</p>

---

## 🎨 Themes (App & Widgets)

Customize the app and every home-screen widget independently across **4 distinct 3D palettes**:
- **Clash Tavern**: Carved oak wood planks, 360° chiseled slate-stone plaques, golden bezels, and emerald/elixir/gold accents.
- **Dark Tavern**: Charred ebony/charcoal wood planks paired with deep obsidian-slate plaques.
- **Material You**: Dynamic colors extracted from your Android wallpaper (Android 12+).
- **Material AMOLED**: Pitch-black `#000000` background with crisp dynamic neon accents for OLED screens.

### App Themes
<p align="center">
  <img src="docs/screenshots/showcase_app_themes.png" alt="Chief Timer App Themes — Clash Tavern, Dark Tavern, Material You, Material AMOLED" width="100%">
</p>

### Home-Screen Widgets (Grid, List, Minimal & Road to Max)
<p align="center">
  <img src="docs/screenshots/showcase_widget_themes.png" alt="Chief Timer Widget Themes — Clash Tavern, Dark Tavern, Material You, Material AMOLED" width="100%">
</p>

---

## 🌟 Highlights

- **🏛️ 100% Village JSON Extraction (TH19 & Builder Base 2.0)**: Full coverage of all 26 export sections — simultaneously tracking Home Village Builders (up to 6 + Goblin Builder), Laboratory, Pet House, **Guardians**, and Builder Base 2.0 (Master Builder, B.O.B, Star Laboratory) with **exact-level HD artwork** fetched on demand, an idle **Star Laboratory** row, and grayscale locked (level 0) items in *Road to max*.
- **⚡ Deterministic Boost & Helper Engine**: Simulates stacking **Builder Potions (10×)**, **Builder Bites (2×)**, **Study Soup (2×)**, Research/Pet Potions, **Clock Tower Potion (`+1h` / `−`, `10×`)** widget pill + automatic `boosts.clocktower_boost` sync from JSON, and one-tap **Builder's Apprentice / Lab Assistant** assignment without drift.
- **🗺️ Smart Plan Tab (Road to Max, B.O.B, Vault & Bedtime)**:
  - **Road to Max (Home Village + Builder Base 2.0)**: Estimates remaining builder/lab/pet days, **Guardians**, Builder Base 2.0 buildings/Star Lab/walls costs (Builder Gold & Builder Elixir), single-open category accordion, and a persistent **Next Upgrade Queue**.
  - **Smart 6th Builder (B.O.B) Planner**: Dedicated B.O.B tracker with per-building Home Village Gear-Up detection (`Cannon`, `Archer Tower`, `Mortar`), quickest Star Lab troop / BB defense picks, and optimal least-time BB hero split (`45` combined levels), plus a quick chip on *Timers*.
  - **Village Vault & Smart Alerts**: Tracks Gem Mine output (with Clock Tower boost), Gem Box alerts, Home Village 45-obstacle spawn cap warnings, **Prospector** helper cooldowns & Gem ROI, CWL Hammer vs. Builder Potion math, and collectible cosmetics (`skins`, `sceneries`, `decos`).
  - **Bedtime Level Up & Interactive Timeline**: Recommends upgrades around your sleep window with viewport-culled idle hatch stripes, CWL conflict markers, and `12h` timeline steps.
- **🔄 Effortless Sync & OS Integration**: Compact 3D green **Sync (`🔄`)** button always accessible on the home banner with spin animation during both manual taps and automatic clipboard **Auto-Sync** on app open — plus a first-run **3D Quick Setup** wizard, **Android Quick Settings Tile**, per-village dynamic launcher shortcuts, tap-to-open Timers widgets, and optional **Clash Companion** (no Accessibility Service required).
- **🔋 Engineered for Performance & Battery (`~9.35 MB` R8 APK)**: AGP 9 R8 code & resource shrinking (`-dontobfuscate`) cutting APK size by ~44% with readable crash traces, 1 Hz Compose leaf isolation, scroll-frozen timer list, `RGB_565` tavern textures, `O(1)` icon caching, and 5s screen-off Live Notification throttling.
- **📅 Live Clash Events & Multi-Account**: Tracks Raid Weekend, Clan Games, League Reset, Season End, and CWL schedules in your local time zone across multiple accounts and custom List, Grid, Minimal, or Road to Max widgets.
- **🌍 Native Localization**: 🇧🇷 **Português (Brasil)** · 🇺🇸 **English** · 🇮🇳 **हिन्दी** · 🇷🇺 **Русский**.

---

## 🚀 Quick Setup / Como Usar

1. **Export Village Data**: Open **Clash of Clans** ➔ **Settings** ⚙️ ➔ **More Settings** ➔ tap **Export Village JSON** (copies to clipboard).
2. **Sync**: Open **Chief Timer** (Auto-Syncs on open with the spinning green `🔄` indicator) or tap the compact green **Sync (`🔄`)** button right on the home banner — or sync from your home-screen widget / floating **Clash Companion** button inside the game.
3. **Add Widgets**: Long-press your home screen ➔ **Widgets** ➔ **Chief Timer** ➔ pick **List**, **Grid**, **Builders only**, **Lab & Pets**, **Minimal**, **Next Free**, **Road to Max**, **War / CWL**, or **Ranked League** and choose your theme.
4. **Optional Live War & Ranked API**: Timers work 100% offline. If you also want live War/CWL and Ranked League data, follow our **[Clash of Clans API Key Guide](docs/API_KEY_GUIDE.md)** and paste your token in **Clash ➔ War & Ranked**.

---

## 📥 Download

Download the latest APK from the **[Releases](https://github.com/Snk-B/Chief-Timer/releases/latest)** page:

<div align="center">

### 👉 **[Download ChiefTimer.apk (v4.2.1)](https://github.com/Snk-B/Chief-Timer/releases/latest)** 👈

</div>

---

## 🛠️ Building from Source

### Prerequisites
- **JDK 17** or newer
- **Android SDK** (compileSdk 37 / Android 15–17 build tools)

```bash
git clone https://github.com/Snk-B/Chief-Timer
cd Chief-Timer
./gradlew assembleDebug
```

Run the unit test suite (`367` tests):
```bash
./gradlew testDebugUnitTest
```

---

## 🔒 Privacy & Permissions

- **Village Data Stays Local**: Your village exports, player tags, and timers are stored strictly on-device (`DataStore` / `SharedPreferences`). Nothing personal is ever uploaded.
- **Network Usage (`INTERNET`)**: Used exclusively to download updated ClashKing unit/building artwork & game data, synchronize live Clash event dates, and check GitHub Releases for app updates.
- **Optional Permissions**: `SYSTEM_ALERT_WINDOW` / `PACKAGE_USAGE_STATS` are optional and used only if you enable the in-game Clash Companion floating button; `POST_PROMOTED_NOTIFICATIONS` powers Android 16+ Live Notifications.

---

## 🙏 Credits & Acknowledgements

**Chief Timer** builds upon the open-source foundations created by:
- **[Kuswaa/clash-timers](https://github.com/Kuswaa/clash-timers)** — Original creator of Clash Timers, the core deterministic countdown/boost engine, and the home-screen widget architecture.
- **[Hy4ri/clash-timers (`feat/material-app-ui`)](https://github.com/Hy4ri/clash-timers/tree/feat/material-app-ui)** — Material 3 / Material You UI foundation.

---

## 📜 Disclaimer & License

This application is an unofficial fan project and is not affiliated with, endorsed, sponsored, or specifically approved by Supercell. For more information, see [Supercell's Fan Content Policy](https://supercell.com/en/fan-content-policy/).

Distributed under the **MIT License**. See [LICENSE](LICENSE) for more details.
