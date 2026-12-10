# Apps（Android APK 下載）

Play Finder 官方 Android App 下載頁：APK＋分享。

## Sub-features

- `apps-download-apk` — 「⬇️ 下載 APK」掣（Android 8.0+，debug 版本，自動更新）
- `apps-share` — 「📤 分享」掣（手機原生分享，或複製下載連結）
- `apps-features` — App 功能介紹（放場即時通知等）

## How to get to it (user POV)

- 開 `https://hkteddychan.github.io/smartplay-live/`，撳 tab「📱 Apps」
  （`aria-controls="panel-apps"`）。

## Driving it with `verification/smartplay_live.py` + browser

Preconditions:

- Baseline：跑 `python verification/smartplay_live.py`，三項齊 PASS。
- Browser 開 Pages，撳入「📱 Apps」tab。

Steps:

- 撳入 tab → 應見到「Play Finder 官方 Android App」卡片＋「⬇️ 下載 APK」掣。
- HTTP 證明（唔下載成個 APK，只驗連結有效）：
  `curl -s -o /dev/null -w '%{http_code}\n' -L https://github.com/hkteddychan/play-finder/releases/latest/download/app-debug.apk`
  應回 200（redirect 後）。
- 撳「📤 分享」→ 應出原生分享／複製連結（桌面 browser 會回落去複製連結）。

## Gotchas

- 下載連結指去 `play-finder` repo（`github.com/hkteddychan/play-finder/releases/latest/download/app-debug.apk`），
  唔係 `smartplay-live` repo——係 rebrand 進行中嘅狀態，唔係斷咗嘅連結；驗證嗰陣認住個 repo 名。
- APK 係 debug 版本，每次改動重新發佈；「自動更新」指發佈流程，唔係手機上面自動更新。
- 驗證下載連結用 HEAD／只驗 status，唔好每次都下載成個 APK。
