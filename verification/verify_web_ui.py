"""無頭瀏覽器 UI 自動驗收：web/index.html（PlayFinder）。

啟動本地靜態 HTTP server 掛載倉庫根目錄，用 Playwright Chromium
headless 分別以 Desktop（1280x800）同 Mobile（375x812）載入
web/index.html，斷言：
  - 零 console.error
  - 零水平溢出（documentElement.scrollWidth <= innerWidth）

對外請求全部 hermetic 處理：DATA_BASE（raw.githubusercontent data
branch）嘅 data/*.json 由本地 data/ 供應，字體／廣告等其他對外
請求回空 200，唔依賴網絡、唔受 live 數據影響。
截圖只寫入 /tmp（或 --screenshot-dir 指定目錄），切勿 commit。

用法：
    python verification/verify_web_ui.py
    python verification/verify_web_ui.py --screenshot-dir /tmp

每種 viewport 輸出一行證據：
    web-ui <viewport> | <YYYY-MM-DD HH:MM HKT> | PASS — <詳情>
全部通過 exit 0；任何一項 FAIL exit 1；Playwright／Chromium
未安裝 exit 2（pytest wrapper 會據此 skip）。
"""

from __future__ import annotations

import argparse
import functools
import http.server
import sys
import threading
from datetime import datetime, timedelta, timezone
from pathlib import Path
from urllib.parse import urlparse

ROOT = Path(__file__).resolve().parent.parent
HKT = timezone(timedelta(hours=8))

VIEWPORTS = (
    ("desktop", 1280, 800),
    ("mobile", 375, 812),
)

DATA_BRANCH_PREFIX = "/hkteddychan/PlayFinder/data/"


def now_hkt() -> str:
    return datetime.now(HKT).strftime("%Y-%m-%d %H:%M HKT")


class _QuietHandler(http.server.SimpleHTTPRequestHandler):
    def log_message(self, format: str, *args: object) -> None:
        pass


def _start_server() -> tuple[http.server.ThreadingHTTPServer, str]:
    handler = functools.partial(_QuietHandler, directory=str(ROOT))
    server = http.server.ThreadingHTTPServer(("127.0.0.1", 0), handler)
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    return server, f"http://127.0.0.1:{server.server_address[1]}"


def _route_external(route) -> None:
    """Hermetic 路由：data branch JSON 用本地 data/，其餘對外回空 200。"""
    url = route.request.url
    parsed = urlparse(url)
    if parsed.hostname == "raw.githubusercontent.com" and parsed.path.startswith(
        DATA_BRANCH_PREFIX
    ):
        rel = parsed.path[len(DATA_BRANCH_PREFIX):]
        # fetchFeed('data/x.json') + DATA_BASE(.../data/) → .../data/data/x.json
        if rel.startswith("data/"):
            rel = rel[len("data/"):]
        local = ROOT / "data" / rel
        if local.is_file():
            route.fulfill(
                status=200,
                content_type="application/json",
                body=local.read_bytes(),
            )
            return
        route.fulfill(status=404, content_type="application/json", body=b"{}")
        return
    if parsed.hostname in ("127.0.0.1", "localhost"):
        # 頁面喺 /web/index.html，相對 data/x.json 會變 /web/data/x.json；
        # 本地驗收用倉庫根目錄 data/ 供應，模擬 Pages 部署佈局。
        marker = "/data/"
        if marker in parsed.path and parsed.path.endswith(".json"):
            local = ROOT / "data" / parsed.path.split(marker, 1)[1]
            if local.is_file():
                route.fulfill(
                    status=200,
                    content_type="application/json",
                    body=local.read_bytes(),
                )
                return
        route.continue_()
        return
    content_type = "text/css" if url.endswith(".css") or "css" in url else "text/javascript"
    route.fulfill(status=200, content_type=content_type, body=b"")


def run_checks(screenshot_dir: Path | None = None) -> list[dict]:
    """跑晒所有 viewport，回傳結果 dict list；Playwright 缺席時拋 ImportError。"""
    from playwright.sync_api import sync_playwright

    screenshot_dir = screenshot_dir or Path("/tmp")
    server, base_url = _start_server()
    results: list[dict] = []
    try:
        with sync_playwright() as pw:
            browser = pw.chromium.launch()
            try:
                for name, width, height in VIEWPORTS:
                    page = browser.new_page(viewport={"width": width, "height": height})
                    console_errors: list[str] = []
                    page.on(
                        "console",
                        lambda msg: console_errors.append(msg.text)
                        if msg.type == "error"
                        else None,
                    )
                    page.route("**/*", _route_external)
                    page.goto(f"{base_url}/web/index.html", wait_until="networkidle")
                    page.wait_for_timeout(500)
                    dims = page.evaluate(
                        "() => ({scrollWidth: document.documentElement.scrollWidth,"
                        " innerWidth: window.innerWidth})"
                    )
                    shot = screenshot_dir / f"pf-web-ui-{name}.png"
                    page.screenshot(path=str(shot))
                    overflow = dims["scrollWidth"] > dims["innerWidth"]
                    ok = not console_errors and not overflow
                    results.append(
                        {
                            "viewport": name,
                            "width": width,
                            "height": height,
                            "console_errors": console_errors,
                            "scroll_width": dims["scrollWidth"],
                            "inner_width": dims["innerWidth"],
                            "overflow": overflow,
                            "screenshot": str(shot),
                            "ok": ok,
                        }
                    )
                    page.close()
            finally:
                browser.close()
    finally:
        server.shutdown()
        server.server_close()
    return results


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="PlayFinder web UI headless acceptance")
    parser.add_argument("--screenshot-dir", default="/tmp")
    args = parser.parse_args(argv)
    try:
        results = run_checks(Path(args.screenshot_dir))
    except ImportError:
        print(f"web-ui | {now_hkt()} | SKIP — Playwright 未安裝")
        return 2
    all_ok = True
    for r in results:
        label = f"web-ui {r['viewport']} {r['width']}x{r['height']}"
        if r["ok"]:
            print(
                f"{label} | {now_hkt()} | PASS — 零 console.error、"
                f"scrollWidth {r['scroll_width']} <= innerWidth {r['inner_width']}、"
                f"截圖 {r['screenshot']}"
            )
        else:
            all_ok = False
            print(
                f"{label} | {now_hkt()} | FAIL — console.error "
                f"{r['console_errors']!r}、scrollWidth {r['scroll_width']}、"
                f"innerWidth {r['inner_width']}、截圖 {r['screenshot']}"
            )
    if all_ok:
        print("web UI 無頭瀏覽器驗收全部通過（desktop／mobile）")
        return 0
    print("web UI 驗收有失敗項")
    return 1


if __name__ == "__main__":
    sys.exit(main())
