"""無頭瀏覽器 UI 驗收嘅 pytest wrapper（verification/verify_web_ui.py）。

Playwright／Chromium 未安裝嗰陣乾淨 skip，唔好令成套 CI 紅；
有安裝就真跑 desktop 1280x800 + mobile 375x812，斷言零
console.error、零水平溢出。截圖只落 /tmp，唔入倉庫。
"""

from __future__ import annotations

import sys
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "verification"))

pytest.importorskip("playwright", reason="Playwright 未安裝，跳過無頭瀏覽器驗收")

import verify_web_ui  # noqa: E402


@pytest.fixture(scope="module")
def ui_results():
    try:
        return verify_web_ui.run_checks(Path("/tmp"))
    except Exception as exc:  # Chromium binary 缺席等環境問題 → skip，唔係 fail
        if "Executable doesn't exist" in str(exc) or "playwright install" in str(exc):
            pytest.skip(f"Chromium 未安裝：{exc}")
        raise


def test_desktop_no_console_error_no_overflow(ui_results):
    desktop = next(r for r in ui_results if r["viewport"] == "desktop")
    assert (desktop["width"], desktop["height"]) == (1280, 800)
    assert desktop["console_errors"] == []
    assert desktop["scroll_width"] <= desktop["inner_width"]


def test_mobile_no_console_error_no_overflow(ui_results):
    mobile = next(r for r in ui_results if r["viewport"] == "mobile")
    assert (mobile["width"], mobile["height"]) == (375, 812)
    assert mobile["console_errors"] == []
    assert mobile["scroll_width"] <= mobile["inner_width"]


def test_screenshots_only_in_tmp(ui_results):
    for r in ui_results:
        shot = Path(r["screenshot"])
        assert shot.parent == Path("/tmp")
        assert shot.is_file() and shot.stat().st_size > 0
