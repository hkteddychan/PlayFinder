# worker/ — Cloudflare mirror worker

搬自 `hkteddychan/smartplay-live-vault`（private）`worker/`，2026-12-05 依 #306／#140 D2 合併入 monorepo。歷史由 `git subtree add` 保留。

- 檔案：`worker.js`（mirror + poller，cron 每分鐘）
- `wrangler.toml`：`name = "smartplay-live-mirror"`
- Secrets 只放 Wrangler secret，repo 只寫變數名：`GITHUB_PAT`、`RUN_KEY`、`TG_BOT_TOKEN`

Deploy：

```
cd worker && npx wrangler deploy
```

vault repo 嘅 `audit/`（安全審計）**唔會**搬入呢個 public repo，維持留喺 private vault。
