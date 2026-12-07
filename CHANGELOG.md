# Changelog

All notable changes to this project are listed here. The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and versions follow [Semantic Versioning](https://semver.org/).

1.0.2 is the first version published on GitHub. Earlier versions were shared privately.

## [Unreleased]

## [4.2.0] - 2026-12-07

### Added

- **Official Clash Font Picker & Optional Widget Font Sync:** Added the official Clash font from the Supercell Fan Kit (`clash_regular.ttf` / `clash_bold.ttf`) alongside *Lilita One* (default) and *System font* in *Settings → Personalization → Font*. Added an **Apply font to widgets** toggle (off by default) that renders widget headers, section titles, upgrade names, and *Road to max* values in the selected app font (`WidgetTextImage`) while keeping live countdowns as native `Chronometer` views.
- **Per-Helper Notification Channels & Helper Detail Sheet:** Added dedicated notification channels for **Builder's Apprentice** (`helper_apprentice_v1`) and **Lab Assistant** (`helper_lab_assistant_v1`) so each helper can use its own sound, updated the 4-helper dashboard card with official portraits, and added a tappable **Helper Detail** bottom sheet with level info, cooldown status, and a direct shortcut to that helper's channel settings.
- **Village Maxed Celebration Sheet (`VillageMaxedSheet`):** Added a one-time celebration bottom sheet with an animated sticker and confetti burst when a synced village reaches 100% maxed for its Town Hall (respecting *Eco animations* and reduced-motion preferences).
- **Seasonal Effects & Optional Winter Village Widget Theme:** Added holiday header decorations (*Winter cap*, *Autumn hat*, *Party cap*, *Diya*, *Lantern*), gentle interactive snowfall during Clashmas (Dec 20–26, placed outside `glassSource` for zero Liquid Glass overhead), the **Winter Village** festive theme across all 4 home-screen widgets (with automatic Dec 27 revert via `AlarmManager`), a one-time Clashmas widget offer sheet, a master **Seasonal effects** toggle in Settings, and live preview controls in Developer Options.
- **Update History & Quick-Adjust Dialogs:** Added `-5` / `-1` / `+1` / `+5` quick-adjust buttons to numeric setting dialogs and app version history tracking in Developer Options.

### Improved

- **Richer Finish Notifications (`Notifier.kt`):** Finish and free-slot alerts now display actual building/upgrade or helper artwork (`setLargeIcon`), expanded multi-line `InboxStyle` details, an **Open game** action button, and separated tap targets (notification body opens Chief Timer; *Open game* launches Clash of Clans).
- **Auto-Shrinking Tab Labels:** Bottom navigation and filter pill labels now shrink to fit on a single line instead of wrapping on larger system font sizes.

## [4.1.7] - 2026-12-06

### Added

- **Official Liquid Glass Theme (App & All 4 Widgets):** New 5th theme (`ChiefThemeMode.LIQUID_GLASS`) following iOS 26 Dark HIG — deep OLED dark content surfaces with razor-thin specular rims, automatic crystal-clear floating Liquid Glass bottom bar, **6 live accent tints** (*Gold*, *Silver*, *Blue*, *Emerald*, *Amethyst*, *Coral*) in *Settings → Personalization*, and unified smoked crystal glass styling (continuous seamless header + classic vivid progress bars) across all 4 home-screen widgets (*Chief Timer*, *Road to max*, *Villages Overview*, and *Village Roadmap*).

### Improved

- **Optical AGSL Liquid Glass Shaders (`GlassBar.kt`):** Upgraded capsule and droplet AGSL shaders with analytical rounded-capsule normals (faster & smoother curved corners), deeper convex lens refraction + subtle interior magnification, physical Snell-style RGB chromatic dispersion (`1.12 / 1.00 / 0.88`), dual-direction Fresnel rim highlights + lower internal caustic, diagonal sweeping sheen on tab switches (0 FPS at rest), crystal-clear low-blur transparency (`1.2–3.8 dp`) with real app background capture inside `glassSource`.

## [4.1.6] - 2026-12-06

### Improved

- **Village Progress Precision & Legend (*Road to max*):** Records `0.1%` precision (`overallTenths`/`wallsTenths`, backwards-compatible with existing snapshots), shows sub-day hour deltas when under 24h, plots `0.1%` steps on the sparkline, and adds a color-coded legend (*Town Hall* vs *Walls* with live values).
- **Gold Pass Support in *Bedtime level up* & Calendar:** Applies active Gold Pass Builder & Research reductions to candidate durations, costs, and finish times in *Bedtime level up* and *TimerCalendar* (leaving Pets and Builder Base unchanged), and displays an active Gold Pass indicator under the sleep card.

### Fixed

- **Full Hero Equipment List (*Road to max*):** Removed the hardcoded 10-item cap on `EquipmentOverviewCard` so *All* displays every equipment item (not only the first 10 Epics), and added item counts to the *All* and per-hero filter chips.

## [4.1.5] - 2026-12-05

### Added

- **Scrollable Village Roadmap Home-Screen Widget (*RoadmapWidget*):** New 4×3 resizable scrollable home-screen widget (`RoadmapWidgetReceiver`, `RoadmapListService`, `RoadmapWidgetUpdater`, `RoadmapWidgetConfigActivity`) styled across all 4 widget themes (3D Tavern, Dark Tavern, Material You, Material AMOLED) with beveled card slots, golden icon frames, **Builder Queue** & **Laboratory** section headers, active playstyle + hero-slot badge, compact durations, color-coded resource costs, green highlights for idle builders/Lab, Apprentice migration (or cycle summary) footer, instant refresh when switching playstyle or hero count in-app, quick account switching on multi-account setups, and deep-link tap directly to *Plan → Roadmap*.

## [4.1.4] - 2026-12-04

### Added

- **Adaptive Village Roadmap Sub-Tab (*Plan → Roadmap*):** Automatically recommends the best upgrade playstyle for your synced village (*Catch Up / Farm*, *Offense / War*, *Balanced*, or *Heavy Defenses*), lets you lock `0–3` builders on Heroes per account, schedules every builder lane in real finish order with immediate next + follow-up steps (Gold Pass & pinned queue aware), provides Apprentice migration guidance and Laboratory next-research picks, and generates dynamic Golden Rules (Hero allocation, Apprentice focus, Wall overflow, Books & Hammers breakeven, and CWL alerts).
- **Helper Upgrade Impact Comparator:** Compares total remaining village/lab days across every level of Builder's Apprentice (`0–8`) and Lab Assistant (`0–12`), showing days saved vs. Lv. 0, marginal days gained per level, and official gem costs (`500`–`1000 💎`).

### Fixed

- **Merged Defenses Accounting (TH16–TH19):** Added `RoadToMaxCalc.effectiveHomeCount` across *Road to max*, *Bedtime*, and *Roadmap* so defenses consumed by merges (Ricochet Cannon, Multi-Archer Tower, Multi-Gear Tower, Super Wizard Tower, TH19 Firecracker Tower, and TH17+ Eagle Artillery) never appear as ghost Lv. 0→1 buildings.
- **Exact 23h Helper Cycle in *Road to max* Forecast:** Updated `StrategyPlanner.roadForecast` to use the real 23h helper cycle (`-8h/23h` Apprentice, `-12h/23h` Lab Assistant).

## [4.1.3] - 2026-12-02

### Added

- **Town Hall 19 Themes (Archer, Barbarian & Wizard Hall):** Parses `building_variants` from the village export, bundles high-resolution 384 px TH19 themed artwork, automatically displays an account's owned theme, and lets TH19 players with 2+ themes tap the Town Hall icon on *Timers* to pick their theme per account (with a one-time tooltip hint). Propagates the resolved theme across the Account Switcher, *Road to max*, and the *Road to max* widget.
- **Town Hall Artwork Guard Tests:** Added `TownHallArtTest` and `TownHallThemesTest` to verify every Town Hall level (`1..maxTownHall`) and TH19 theme has bundled artwork.

### Improved

- **Live Notification Day & Tomorrow Awareness:** Expanded Live Notification subtitles now distinguish today, tomorrow (*"Finishes tomorrow at HH:mm"*), and later dates when an upgrade finishes after midnight, automatically refreshing across midnight.
- **Clipboard Sync Diagnostics:** Logs safe Android clipboard metadata (`hasClip`, item count, MIME types, SDK version — never clipboard content) in *Recent activity* when a clipboard read returns no text.

## [4.1.2] - 2026-11-29

### Added

- **Optional Liquid Glass Floating Bottom Bar (Android 12+):** Translucent frosted-glass navigation capsule with AGSL optical edge refraction (Android 13+), interactive refractive droplet lens with pop-forward & velocity-coupled jelly physics on tap/scrub, soft borderless resting pill, and 3 intensity levels (*Low*, *Medium*, *High*) in *Settings → Personalization*.
- **Optional Scroll Motion Blur:** Subtle scroll-linked motion blur (off by default for zero overhead) with automatic `JankMeter` performance guidance.

### Improved

- **Unified Haptic Feedback:** Centralized tactile feedback across UI controls and bottom-bar scrubbing.
- **Settings & B.O.B Sheet Polish:** Added collapsible look cards in *Personalization*, a 3-stop village slider for finish alerts (*Home Village*, *Builder Base*, or *Both*), and cleaner scroll behavior in the B.O.B sheet.

## [4.1.1] - 2026-11-28

### Improved

- **On-Demand Wavy Progress Animation in *Road to max*:** Re-enabled the smooth ~30 FPS GPU wave motion on *Plan → Road to max* progress bars strictly while that tab is visible, automatically pausing (0 FPS / 0 GPU) whenever switching tabs, swiping, minimizing the app, turning off the screen, or enabling Eco Animations / Android Battery Saver.

## [4.1] - 2026-11-28

### Added

- **Compact Animated Home Sync Button:** Added a compact 3D green Sync icon button always visible next to *Sync details* on the home banner, spinning smoothly during both manual taps and automatic clipboard Auto-Sync on app open.
- **Exact-Level Artwork & Idle Lab Icons:** Added on-demand ClashKing fetching (`RemoteIcons.ensureLevel`) for exact upgrading building/trap levels plus `icon_paths.json` memory caching, and added an idle **Star Laboratory** row with current-level artwork for both Home and Builder Base labs.
- **Locked Items in Grayscale:** Items at level `0` (not yet unlocked/built) in *Road to max* now render in black-and-white (`0.7f` alpha) for instant visual contrast.
- **Clock Tower Potion Widget Pill & Smart 6th Builder (B.O.B) Planner:** Added a tappable Clock Tower Potion (`+1h` / `−`, `10×` for BB builders & Star Lab) pill to Builder Base widget headers, a full B.O.B 6th Builder planner with per-building Gear-Up detection and optimal hero split, quick Gold Pass / B.O.B chips on *Timers*, a first-run 3D **Quick Setup** wizard, and a 1-tap native Android battery optimization prompt.
- **Timeline & Accordion Polish:** Added viewport-culled `IdleHatch` stripes, `12h` timeline ticks, compact lane labels, scrollable legend, and single-open category accordion in *Road to max*.

### Fixed

- **Clock Tower Game Boost Sync:** Active `boosts.clocktower_boost` timers from the village export now create a `10×` Clock Tower window automatically (preventing double-counting with manual modifiers) so Builder Base, Star Lab, and widget countdowns match the game.
- **Builder Hall Max Level & Scroll Stability:** Builder Base timer cards now display Builder Hall max levels, idle Lab/Star Lab rows hide max-level captions, and `wiggleOnTap` cancels cleanly on scroll drag.

### Performance & Optimization

- **R8 & Resource Shrinking (`-dontobfuscate`):** Enabled AGP 9 R8 shrinking and resource shrinking while preserving readable crash stack traces, cutting signed APK size by ~44% (~16.8 MB → ~9.35 MB).
- **1 Hz & Scroll Recomposition Hygiene:** Isolated 1-second timer ticks into leaf composables, quantized progress bar redraws, froze timer list model updates during active scroll/fling, gated 30 FPS wave animations to active timers, and set `beyondViewportPageCount = 0`.
- **Memory, Battery & Notification IPC:** Decoded opaque tavern textures as `RGB_565` (−50% texture RAM), added `O(1)` `WidgetIcons` key/level caching + `onTrimMemory`, bounded `ExportParser` JSON LRU cache, DataStore write guards, Live Notification IPC caching, and 5s screen-off notification throttling with instant screen-on wakeup.

## [4.0] - 2026-11-25

### Added

- **Builder Base 2.0 Road to Max:** Full Home Village vs. Builder Base switcher inside *Road to max* with Master Builder estimates, Star Laboratory progress, Builder Gold / Builder Elixir totals, and Builder Base Wall progression.
- **Home Village Guardians Category:** Dedicated Guardians tracking (`G`) inside *Road to max* alongside Defenses, Buildings, Traps, and Heroes.
- **Village Vault & Smart Dashboard Alerts:** Added `VillageVaultCard` tracking Gem Mine + Clock Tower daily/monthly gem yield, Gem Box detection, Home Village 45-obstacle spawn cap warnings, and collectible counts (skins, sceneries, decorations, obstacles, Clan House parts), plus dismissible smart alerts on the *Timers* screen.
- **Prospector Helper, Gem ROI & CWL Medals Analyzer:** Added the 4th Village Helper (**Prospector**) to helper cooldowns and Ore Farming simulations, a Helper Hut Gem ROI planner, and a CWL Hammer vs. 4× Builder Potions breakeven calculator.
- **Next Upgrade Queue:** Pin and prioritize remaining *Road to max* upgrades into a persistent, auto-reconciling queue that removes finished items automatically on sync.
- **Quick Settings Tile & Dynamic App Shortcuts:** Added an Android Quick Settings Tile (`StatusTileService`) showing free builders or next finish time, plus dynamic launcher shortcuts (`VillageShortcuts`) to open directly into any synced village.
- **Tap-to-Open on Timers Widgets & Enriched Share Card:** Clicking anywhere on the Timers List/Grid widgets (outside Sync/Boost actions) opens the app, and exported Share Village cards now include Village Vault summary metrics.

## [3.1] - 2026-11-25

### Added

- **Equipment & Ores Overview:** Hero-filterable tracker in *Road to max* with Common vs. Epic rarity tags, next `+3` milestone ore targets, and total Shiny / Glowy / Starry Ores remaining.
- **Auto Gear-Up Detection (Road to B.O.B):** Automatically reads Home Village Gear-Up completion (`0/3` → `3/3`) from your village export.
- **Alchemist Conversion Planner:** Added an interactive **Alchemist** tab in Strategy with daily Gold/Elixir & Dark Elixir limits (`Lv 1–7`), bonus yield, and a `25% / 50% / 100%` resource simulator.
- **Village Progress Sparkline & TH Readiness:** Visual history chart with daily builder pace and an Offense vs. Defenses & Walls Town Hall Readiness indicator.
- **In-App All Villages Overview & Clash Event Alerts:** Quick multi-account live summary inside the account switcher and direct event notification toggles inside **Clash → Events**.
- **Interactive Timeline:** Added Sleep Window shaded bands, dashed CWL war markers, and tap-to-inspect upgrade bar details with cost, exact finish times, and sleep/CWL conflict warnings.

### Fixed & Optimized

- **Readable Crafted Defense Badges:** Replaced cryptic 3-letter initials (`HCH`, `HCD`, `CAP`) with localized attribute labels (`HP`/`VIDA`, `DMG`/`DANO`, `AOE`/`ÁREA`, `PSN`/`VEN.`, etc.) and localized parent titles.
- **Icon Pipeline & Calendar Speed:** Switched `WidgetIcons` to 2-pass `inSampleSize` decoding + memory-bounded Bitmap LRU + shared `ImageBitmap` caching, stopped recalculating 21-day Bedtime queues every minute, cached bar brushes, and culled off-screen horizontal timeline bars.
- **Adaptive Companion Polling:** Added idle backoff polling (`1.5s` → `10s`) and free-builder / ready-helper badge indicators in `CompanionService`.

## [3.0] - 2026-11-24

### Added

- **Gold Pass auto-discount in Road to max & widget:** automatically applies active builder/lab reductions while keeping 0% on Pets and Hero Equipment ores, with a quick toggle to inspect base totals.
- **Real calendar finish forecast & TH bottleneck:** predicts completion dates factoring in Builder's Apprentice and Lab Assistant, highlighting whether Lab, Heroes, Pets, or Builders are the current bottleneck.
- **Road to B.O.B (6th Builder) & Attack Essentials:** tracks Builder Base Troop Lv 18, Defense Lv 9, combined BB Heroes Lv 45, and core TH offense upgrades.
- **Wall Loot Simulator:** estimate how many walls can be upgraded immediately for a chosen loot budget (including Gold Pass discount).
- **Helper ROI & 10x Potion × Sleep Warning:** shows daily/weekly hours saved, best active target, Goblin benchmark (40 gems = 24h), and warns when a simulated potion finishes during your sleep window.
- **Pre-sleep reminder, Sync diff summary, `.json` Backup & Restore, and All-Villages Overview Widget (`OverviewWidget`).**
- **Eco animations & Android Battery Saver mode:** pauses continuous tube wave redraws automatically in Power Save mode or via *Battery saver animations* in Personalization.

### Performance & Fixed

- Virtualized *Road to max* into its own `LazyColumn`, cached 3D plaque/banner/shield geometry with `drawWithCache`, isolated 1-second timer recompositions, moved top-bar/sub-tab transitions to GPU `graphicsLayer`, and fixed `GameIconCache` + *Plan* tab account chip touch handling.
- Standardized repository links to `Snk-B/Chief-Timer` with case-insensitive APK release URL checks.

### Added

- Gold Pass reminder on the Timers tab: on Day 4 and Day 8, a Gold Pass player below 15% or 20% gets a dismissible "update your builder boost?" banner (the unlock days are not confirmed against the game).
- Settings: removed the "Changes save automatically" line.
- Settings: the "Sync from clipboard when the app opens" switch moved to Developer options (still on by default), so the Your village card is gone.
- Idle reminder (off by default): a notification when a builder or the lab has sat free for 1 to 12 hours since your last sync.
- Timers: the village card shows the total builder work and lab time left.
- App icon shortcuts: long-press the icon for Sync from clipboard and Open game.
- Support tab: Recent activity moved into Developer options (the issue report still includes it); it now has Copy and Share buttons.
- Header button now shows the installed game's icon with "Open game" (plain arrow icon if the game is not installed).
- Widget theme: new "Material pitch dark" theme: your Material You colours on a true black panel.
- Settings: removed the Player name row; rename an account from the account drop-down on the Timers tab.
- Timers tab: the Boosts & Events card is replaced by three stat tiles (builders busy, next free builder, next lab) and nothing else (the Potions & helpers card was dropped).
- Easter egg: the title shakes for as long as the sound plays.
- Settings: Gold Pass and Clock Tower options now sit in their own cards.
- Clock Tower: detected from the export (building `1000039`, `boosts.clocktower_boost` and `boosts.clocktower_cooldown`). The widget's Builder Base line gets a read-only cooldown chip (List, Grid and Minimal) that counts down with the other pills; missing, zero or invalid values show nothing. A Settings switch turns it off. Pet Potion (`pet_boost`) was already detected.
- Clock Tower ready alert: a notification when the exported cooldown ends (same sound and Do Not Disturb choice as upgrade alerts; own switch in Settings; needs finish alerts on). It fires once per export.
- Support: Diagnostics now starts with a health checklist (saved village, notifications, exact alarms, battery, icons) and Copy / Share report buttons. Report an issue copies that report and opens a GitHub issue to paste it into. The report never includes the player tag or name. "See open issues" is now a button.
- Android 17: the widget's rows are now sent inside the widget instead of being fetched by the launcher through the list service (CT1.2, which had no service, drew correct icons on Android 17). Older Android versions are unchanged; if the rows are too large to send, it falls back to the service and logs that in Recent activity.
- Themed app icon: a monochrome icon layer, so on Android 13+ the icon follows your wallpaper colours when "Themed icons" is turned on in your launcher or wallpaper settings.
- Easter egg: hold the app title for 3 seconds.
- Gold Pass: the game's export has no Gold Pass data, so you set it yourself. A popup asks once a month (Gold Pass with its Builder and Research reductions of 10, 15 or 20%, or Silver/free), and Settings has the same choice any time plus a switch to stop the monthly question. It is used for each job's progress bar, since the game's exported times already include the discount and are not reduced again.
- Hidden developer options: tap the Support tab 11 times within 4 seconds. For now it can switch the app icon between "Follow my phone" (themed icons, the default) and "Always colour", and reset the Gold Pass popup for testing. Leaving the page hides it again.
- Clock Tower chip: once the cooldown is over (or the export shows none) it stays on the widget as a gold check mark next to the Clock Tower icon instead of disappearing.
- Header button (Timers tab, top right): opens Clash of Clans' More Settings, where Export Data is. Developer options also has an "Open a game link" box for trying other links.
- Study Soup: a **Soup** button on the widget's Lab line (List, Grid and Minimal) and an "active, time left" pill, and an active soup is read from the village export (`boosts.lab_consumable`). Its saving is adjustable in Settings.
- An active Builder Bite is now read from the village export (`boosts.builder_consumable`), like the potions, instead of only from the Bite button.
- A short animated start-up screen with the app icon, drawn over the theme's own background. Tap to skip; it plays only on a fresh launch.
- The system start-up screen no longer flashes a white icon before the animation; it shows only the theme background.
- Releases are automated: a push to `main` builds the APK, then waits for the maintainer's approval before creating the next `CT` tag and GitHub Release with the APK attached. The version number comes from the newest `CT` tag (CT2.3 → CT2.4 … CT2.9 → CT3.0).
- Support tab tidy-up: Last crash, Widget diagnostics, Saved village and Widget text preview now sit together in one collapsed Diagnostics card, and the About card has aligned, grouped sections.
- Sync from the clipboard automatically when the app opens (Settings → Village, on by default). Only a fresh Clash of Clans export is used, once.
- Recent activity keeps the latest 100 entries and drops older ones by itself.
- Support → Recent activity is collapsed behind a + / − header and has a Clear activity button.
- The "Next finish" line in the Timers summary card is now a highlighted chip.
- A highlighted completion-time chip on every running timer card in the Timers tab.
- The Timers account switcher and filter chips now fade out and collapse together while you scroll down the list and come back when you scroll up (the title stays).
- Support → About has a prominent Check for updates card plus Report an issue, Request a feature and See open issues buttons.
- Custom sound for finished upgrades.
- A **Check for updates** button in Support → About that opens the latest GitHub release in the browser (the app stays offline). The app now shows its version as `CT2.2`.
- A third widget style, Minimal: black card, white dot-matrix type (Doto, SIL OFL), thin progress lines and a red accent. It scrolls like the others and keeps the helper, Goblin and potion buttons.
- A "Follow Do Not Disturb" switch in Settings → Notifications (on by default): finish alerts stay quiet during Do Not Disturb and use the notification volume. Turn it off for the old alarm-style alert that rings through Do Not Disturb.
- The Timers account dropdown shows each account's Town Hall level next to its name, with a round picture of the Town Hall at that level.
- The small widget size now scrolls through every timer instead of showing 3 and "+N more".
- The List and Grid widgets now scroll, so every timer fits however small you make them.
- A second widget style, Grid: round progress rings with the building icon in the middle, grouped by Builders, Lab, Pets and Builder Base, with the helper button and the Goblin badge. Choose it when you add or reconfigure a widget; List stays the default.
- Language picker in Settings and a first Russian translation. More languages can be added with one XML file; see CONTRIBUTING.md.
- Small home-screen widget layouts with the soonest running upgrades.
- Widget themes: Material You, Clash, Dark and Light. Choose a default in Settings or override it per widget.
- Tablet and foldable layouts with a navigation rail and a two-column timers grid.
- In-app Help guide with step-by-step sync and widget setup instructions.
- Russian translations for the new widget theme, Help and small-widget texts.

### Fixed
- Widget progress bars now follow the chosen theme: Clash keeps the original green, Dark and Light use their own fixed colours (and a fresh neutral look), and only Material You follows the phone's accent. Fixes unreadable dark-on-dark rows in Light.

- When several upgrades finish together, only the first notification makes a sound.
- An active research potion is now read from the village export (`lab_boost`), like the builder potion. The pet potion is read too if the game names its field with "pet" and "boost".
- Small widget row count now follows the actual widget height.
- Widget setup screen no longer hides its title under the status bar, and the theme choices are listed vertically.
- The notification icon is now the new stopwatch image.
- The small widget's soonest-timers list only includes running upgrades, not completed rows.
- The widget "+X more" label now follows the selected language.

## [1.0.2] - 2026-11-03

### Fixed

- Fixed a crash at start-up on Android 10 that affected 1.0 and 1.0.1. It came from code optimization in the release build.

### Changed

- Release builds no longer use code shrinking or optimization, so the app runs reliably across phones and Android versions. The APK is larger as a result, about 9 MB instead of about 2 MB.

## 1.0.1 - 2026-11-03

### Added

- Crash reporting that stays on the phone: a crash screen, and a **Last crash** section in the app with Copy, Show and Clear.
- A notification that opens the crash screen when the app crashes in the background.

## 1.0 - 2026-11-03

First release.

### Added

- Home screen widget with builder, laboratory and pet house timers, live countdowns and progress bars.
- Sync from the game's village data export through the clipboard.
- Finish times that include Builder's Apprentice and Lab Assistant sessions, potions and Builder Bites.
- Support for the event Goblin Builder.
- Notifications when a builder, the lab or the pet house is free.
- Settings for boost strength, helper savings, helper interval and builder count.

[3.1]: https://github.com/Snk-B/Chief-Timer/releases/tag/v3.1
[3.0]: https://github.com/Snk-B/Chief-Timer/releases/tag/v3.0
[1.0.2]: https://github.com/Snk-B/Chief-Timer/releases/tag/v1.0.2
