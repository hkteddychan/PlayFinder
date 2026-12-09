# VERIFICATION — smartplay-live Worker

## Goal
驗證 Cloudflare Workers 佈署健康：`smartplay-live-mirror.teddy-spot.workers.dev/health` 回 200。

## 檢查項
- `verification/smartplay_live.py`：GET health endpoint，驗證 HTTP 200 與 body。

## 如何執行
```bash
python verification/smartplay_live.py
```

## 預期輸出
```
OK https://smartplay-live-mirror.teddy-spot.workers.dev/health -> 200
smartplay-live Worker healthy
```

## 與 CI
每日 30 分鐘 Cron 執行；失敗於 Telegram Debug topic (72608) 發出 BLOCKED。
```