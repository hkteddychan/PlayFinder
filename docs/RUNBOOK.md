# PlayFinder — RUNBOOK

操作手冊：重啟、rollback、secret 輪換、數據爆量應對。
系統全貌見 `docs/ARCHITECTURE.md`；審計記錄見 `docs/AUDIT.md`。
最後核實：2026-12-11（對照當日 `main` 代碼）。

## 系統一覽

| 部分 | 位置 | 部署方式 |
| --- | --- | --- |
| Mirror Worker | `worker/worker.js` + `worker/wrangler.toml` | `cd worker && npx wrangler deploy`，或 Actions `worker-deploy.yml` |
| 網站 | `web/` | GitHub Pages（`update-data.yml`，`web/**`／`data/**` push 觸發）＋ Cloudflare Workers Builds 靜態站 |
| Poller（server 監察＋通知） | `poller/` | systemd `smartplay-poller.service`，`/opt/smartplay`，失敗經 `smartplay-alert@.service` 通知 |
| 數據 | `data/*.json` | Worker 每 ~2 分鐘 commit，雙寫 `main` + orphan `data` branch（未 cutover）；Web／Android 讀 `data` branch |
| 後備 mirror | `fetch_data.py` | 人手執行，原子寫入 `data/*.json` + `meta.json` |

健康檢查：

```sh
curl -s https://smartplay-live-mirror.teddy-spot.workers.dev/health  # 預期 200
curl -s https://smartplay-live-mirror.teddy-spot.workers.dev/       # 預期 200，列 endpoints
curl -s -o /dev/null -w '%{http_code}\n' https://hkteddychan.github.io/PlayFinder/
curl -s https://raw.githubusercontent.com/hkteddychan/PlayFinder/data/data/meta.json
# 睇 generated_utc / generated_hk 有冇更新（mirror 有冇停）
```

## 重啟

### Worker（Cloudflare）

Worker 無「重啟」掣；重新部署即重啟：

```sh
cd worker && npx wrangler deploy
```

手動觸發一次 mirror（唔等 cron）：

```sh
curl 'https://smartplay-live-mirror.teddy-spot.workers.dev/run?key=<RUN_KEY>'
# 回 202 即已接受（async 跑，睇 log／下一個 commit 確認）
```

注意 commit lock：上次 mirror commit ＜150 秒內會 skip，唔係故障。

### Poller（systemd）

```sh
sudo systemctl restart smartplay-poller.service
sudo systemctl status smartplay-poller.service
journalctl -u smartplay-poller.service -n 100 --no-pager
```

Unit 有指數退避重啟（5s 起、倍增、上限 300s）＋ start limit（5 次／300 秒）；
crash loop 會退避後停低並觸發 `smartplay-alert@smartplay-poller.service` 發
Telegram 警告，唔會無限狂刷。改完 `/opt/smartplay/.env` 要 restart 先生效。

### 網站（Pages）

唔使手動重啟。`web/**` 或 `data/**` 有 push 即觸發 rebuild；想強制 rebuild
就去 Actions 頁手動 dispatch `update-data.yml`（deploy 有 retry 階梯）。

### 後備 mirror（fetch_data.py）

Worker 停咗先用，唔好同 worker 同時寫同一批檔：

```sh
python3 fetch_data.py
# 睇輸出：逐 dataset 成功／失敗；data/meta.json 會有 generated_utc、
# generated_hk、succeeded_datasets、failed_datasets、success_count、
# failure_count、dataset_records。失敗 dataset 保留舊完整檔。
```

## Rollback

### Worker rollback（首選）

```sh
cd worker
npx wrangler versions list        # 搵上一個好版本嘅 version id
npx wrangler rollback <version-id>
curl -s https://smartplay-live-mirror.teddy-spot.workers.dev/health
```

無 version id 可用時：`git revert <壞 commit>` 後再 `npx wrangler deploy`。

### 網站 rollback

Pages 部署跟 main HEAD：

```sh
git revert <壞 commit> && git push origin main   # 等 Actions rebuild 完成
```

### 數據 rollback

數據係 worker 自動 commit，唔好用 `git revert` 逐個數據 commit 還原。
正確做法係修好 worker／poller 後等下一個正常 mirror 覆寫；如 LCSD 上游錯數據，
可手動觸發 `/run` 重新拉一次。`data/*.json` 人手唔好直接改，
mirror 兩分鐘內會覆寫（見 `DEV_WORKFLOW.md`）。

雙寫 rollback：worker 而家雙寫 `main` + `data` branch。邊一邊出問題，
讀取端（Web／Android）讀 `data` branch，唔好人手 force-push `data` branch；
修好 worker 等下一個 mirror commit 兩邊一齊更新。背景見 `docs/DATA_SPLIT.md`。

## Secret 輪換

Secret 只放 Wrangler secret／GitHub Actions secret／server 環境檔，
repo 只寫變數名，唔好將值寫入 repo／chat：

| 變數 | 用途 | 存放 |
| --- | --- | --- |
| `GITHUB_PAT` | Worker 讀寫 repo（mirror commit、dispatch Pages） | Wrangler secret |
| `RUN_KEY` | `/run`、`/tg-test` 嘅 auth key | Wrangler secret |
| `TG_BOT_TOKEN` | Worker Telegram 放場通知 | Wrangler secret |
| `TG_TOKEN`、`TG_CHAT`、`TG_THREAD` | Poller Telegram 通知 | `/opt/smartplay/.env` |
| `CLOUDFLARE_API_TOKEN` | Worker deploy | GitHub Actions secret |
| `KEYSTORE_*` / `KEY_*` | Android release signing | GitHub Actions secret |

輪換步驟（逐個做，做完即驗）：

```sh
cd worker
npx wrangler secret put GITHUB_PAT   # 貼新值（只經 secure 渠道傳送，唔貼 chat）
npx wrangler deploy                  # 新 secret 下個 deploy 生效
curl -s https://smartplay-live-mirror.teddy-spot.workers.dev/health
```

輪換後檢查：下一個 mirror commit 有冇正常出現（`git log --oneline -3` 應見
`🔄 Play Finder mirror`），Telegram 放場通知有冇斷。舊 secret 確認新嘅正常運作後先 revoke。

Poller 嗰邊改 `/opt/smartplay/.env` 後：
`sudo systemctl restart smartplay-poller.service`，再睇 journal 確認 cycle 正常。

## 數據爆量

徵狀：mirror commit 變慢／超時、repo 短時間肥大、Pages deploy 排隊。

1. 先睇邊邊爆：`data/meta.json` 嘅 `total_records`、`generated_utc` 有冇更新，
   各 `data/<sport>.json` 大小、`data/hist/` 月度檔。
2. Worker 有 150 秒 commit lock 防重疊；單次 mirror 慢會被下一輪 skip，
   唔使人手干預住，先睇 `/health` 同最近 mirror commit 時間。
3. 活動 `activity-prog`（約 11 MB）只每 15 分鐘 fetch 一次；如 LCSD 回傳異常大，
   可暫時喺 `worker.js` 收緊活動頻率，再 deploy。
4. `data/sessions-state.json` 有 365 日 TTL；`data/notif-state.json` 只留最近
   60 批；`data/hist/` 係永久月度歷史，唔好人手刪，亦唔好刪 `data` branch。
5. 如 repo 肥大到影響 clone，用 shallow／sparse clone 只取所需目錄，
   唔好完整 clone 成個歷史。Bot 工作規範見 `DEV_WORKFLOW.md`。

## 常用檢查

```sh
cd PlayFinder
python3 verification/check_guardrails.py   # 體積預算＋禁臨時註解，預期 PASS
python -m pytest -q                        # 預期全綠
git log --oneline -5                       # 最近 mirror commit 係咪每 ~2 分鐘有
curl -s https://smartplay-live-mirror.teddy-spot.workers.dev/health
systemd-analyze verify ops/smartplay-poller.service ops/smartplay-alert@.service
# 本機無 /opt/smartplay/venv 時會有部署路徑投訴，唔係 unit 錯誤
```
