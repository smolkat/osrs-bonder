# OSRS Bonder (Android) — ⚠️ Deprecated & Moved

> [!WARNING]
> **This repository is deprecated and has been archived.**
>
> All features of **OSRS Bonder** (Bond Runway ring, daily sustainable bond planner, active session timer, quiet-hours-safe reminders, live Bond 6h timing chart, passive GE flips scanner, and smart recurring tiers) have been **merged into [OSRS MoneyMaker (Android)](https://github.com/smolkat/osrs-moneymaker-android)** starting in **v2.0.0**.
>
> Please use and follow **https://github.com/smolkat/osrs-moneymaker-android** for all future updates, builds, and APKs.

---

An ultra-lightweight, zero-runtime-dependency native Kotlin Android app (`com.smolkat.osrsbonder`) built to sustain an Old School RuneScape **Bond** in the **most efficient, non-grindy way possible while protecting your real life**.

Part of the `smolkat` OSRS companion suite alongside [GE Flipper](https://github.com/smolkat/ge-flipper-android), [OSRS MoneyMaker](https://github.com/smolkat/osrs-moneymaker-android), [SkillDex](https://github.com/smolkat/skilldex-android), [BossDex](https://github.com/smolkat/bossdex-android), and [OSRS Worlds](https://github.com/smolkat/osrs-worlds-android).

## Philosophy

Instead of burning out on multi-hour grinds, **OSRS Bonder** flips the math around:
- **Daily Play Cap & Rest Days** — set your comfortable play cap (default `20m/day`) and rest days/week (default `2d/wk`). Your bond target adjusts across *active days only*.
- **Shortest Path Today** — auto-picks the highest **GP per active minute** mix of unlocked recurring runs (minus your passive flips) to finish in minimal real-world minutes.
- **Done for Today — Log Off!** — celebrates hitting your target or cap so you can log off guilt-free.
- **Quiet-Hours-Safe Reminders** — routine and 4h GE limit notifications never wake you up during sleep or interrupt optional work/study focus blocks.

## Features

- **Today** — Hero Bond Runway ring (`vaultGp / live bond price`), live active run timer with gentle break/20-20-20 eye tips, daily GP & play-time budget bars, minimal daily plan, balanced streak, and recent activity ledger.
- **Routines** — Curated Wiki-verified recurring runs (auto-picking your **Best Herb Run** across 10 herbs & your patch count, **Best Bird House Tier**, Zaff's Battlestaves scaled by Varrock Diary, Miscellania, NMZ Herb Boxes, Hops, Cactus Spines, Brewing, and an **F2P First-Bond Launchpad**) **plus all 508 non-obsolete OSRS Wiki hourly money makers** (including Blast Furnace, Processing, Skilling, Collecting, and PvM from `assets/moneymakers.json`, normalized to healthy 15m micro-sessions). Includes search, effort/category filters, live 2% GE tax math, GP/min & GP/hr badges, cooldown countdowns, closest-unlock hints, and **user-settable custom rates & session lengths on every method**.
- **Market** — Live **Old School Bond (`13190`, 0% tax)** timing advisor with custom `Canvas` 6h price chart, fair-value band, red anomaly dots, MAD Modified Z-Score, Wilder RSI-14, and OLS trend slope (adapted from `ge-flipper-android`). Includes a live **Passive Bond Flips** scanner with safety scores, spike/dump penalties, and 4h buy-limit timers.
- **Life & Setup** — Healthy play guardrails, daily play cap (`10m–60m`), rest days/week (`0–3`), **settable quiet hours** (24h time pickers for Wake Up, Sleep Time, and optional Work/Study Focus Block start/end), auto-plan effort/hourly controls, Bond Vault & passive flip estimates, one-tap **OSRS Hiscores import** (all 24 skills incl. Sailing, adapted from `osrs-moneymaker-android`), herb patch & Varrock Diary config, live price modes (`Instant`, `Midpoint`, `1h Avg`, `Patient`), dynamic themes (`System`, `Dark`, `AMOLED`, `Light`), and 4 accent palettes (`Emerald`, `Gold`, `Rune`, `Crimson`).

## Architecture

Pure Kotlin + Android SDK (`minSdk 26`, `targetSdk 35`, `android.useAndroidX=false`, zero runtime third-party dependencies):

```text
app/src/main/java/com/smolkat/osrsbonder/
├── core/        # Pure Kotlin models, 2% tax math, BondPlanner, MarketAnalyzer, BondCatalog
├── data/        # SharedPreferences+org.json store, WikiPriceClient, HiscoresClient, BonderController
├── receiver/    # RoutineReminderReceiver (quiet-hours-safe routine & 4h limit alerts)
└── ui/          # UiTheme, BondRingView/BudgetBarView/BondPriceChartView, Today/Routines/Market/Life
```

## Build & Download APKs (GitHub Actions)

Every push runs JVM unit tests and builds Debug & R8-shrunk Release APKs in `.github/workflows/build.yml`.

```bash
gh run download <RUN_ID> -R smolkat/osrs-bonder -n OSRSBonder-release-apk
```

Publish a versioned release:

```bash
git tag v1.0.0 && git push --tags
```

### Release Signing Secrets

Configure `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, and `RELEASE_KEY_PASSWORD` in repository secrets so every CI build uses the same signing certificate for clean in-place Android updates.

## Attribution

- Live prices: [OSRS Wiki Real-time Prices API](https://prices.runescape.wiki/).
- Player stats: official Old School RuneScape Hiscores JSON API.
- Routine baselines & item IDs cross-referenced from `osrs-moneymaker-android`, `ge-flipper-android`, and `skilldex-android`.
