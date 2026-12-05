# SmartPLAY Live Vault

版本控制 vault for smartplay-live（public mirror repo 2.5GB+，唔適合做 source history）。

## 結構
- `site/` — index.html（全站 SPA）+ fetch_data.py
- `esp32/` — CYD + notifier firmware sketches + feed generator
- `worker/` — Cloudflare Worker mirror（含 TG alert）
- `audit/` — 定期 audit 報告

## 用法
每次改版前後 snapshot 一個 release tag（YYYY-MM-DD-HHMM），方便 rollback。
Worker secrets（GITHUB_PAT / TG_BOT_TOKEN / RUN_KEY）淨係存 CF，永遠唔入呢個 repo。
