# PlayFinder Design System

> Web (`web/index.html`) 與 Android (`android/app/`) 共用同一套語意色票與間距規則。
> 改任何 token 值，必須同步改兩邊同埋呢份文件。

## 品牌色票（Semantic Colour Tokens）

主色係 **Play Green `#00E676`**（運動、活力、有位），底色係深海軍藍 **`#0F172A`**，面板用深藍綠漸變。Web 同 Android 一律深色優先，跟設計參考圖一致。
「新釋放」用比主色更鮮嘅 release green 做高對比標籤，係全站最高優先級嘅視覺訊號。

| Token | Light | Dark | 用途 |
|---|---|---|---|
| `primary` | `#00E676` | `#00E676` | 主行動、active 狀態、品牌 |
| `primary-strong` | `#00C853` | `#00C853` | 漸變深端、hover |
| `primary-soft` | `rgba(5,150,105,.12)` | `rgba(52,211,153,.14)` | 主色淡底（tag、選中底） |
| `on-primary` | `#FFFFFF` | `#022C22` | 主色面上嘅文字 |
| `release` | `#059669` | `#34D399` | 新釋放時段高亮標籤底 |
| `on-release` | `#FFFFFF` | `#022C22` | 新釋放標籤文字 |
| `accent` | `#2563EB` | `#2563EB` | 連結、資訊、排球、focus ring |
| `danger` | `#FF3B30` | `#FF3B30` | 已滿、消失、錯誤 |
| `warning` | `#F59E0B` | `#F59E0B` | 少量餘額、黃金時段 |
| `success` | `#16A34A` | `#4ADE80` | 有餘額、放場 |
| `surface-body` | `#F8FAFC`（Slate 50） | `#0F172A`（Slate 900） | 頁面底 |
| `surface-card` | `#FFFFFF` | `#1E293B`（Slate 800） | 卡片、表格、篩選列 |
| `surface-elevated` | `#F1F5F9`（Slate 100） | `#334155`（Slate 700） | 表頭、浮起層 |
| `text-primary` | `#0F172A`（Slate 900） | `#F1F5F9`（Slate 100） | 主文字 |
| `text-muted` | `#64748B`（Slate 500） | `#94A3B8`（Slate 400） | 次要文字 |
| `border-default` | `#E2E8F0`（Slate 200） | `#334155`（Slate 700） | 邊框、分隔線 |
| `border-strong` | `#CBD5E1`（Slate 300） | `#475569`（Slate 600） | 強調邊框 |

Web 以 CSS 變數實作（`:root` 係 light，`@media (prefers-color-scheme: dark)` 覆寫），
Android 以 Material 3 `lightColorScheme` / `darkColorScheme` 實作，`primaryContainer`
用 `primary-soft` 嘅實色等值（Light `#D1FAE5`、Dark `#064E3B`）。

## 間距與形狀

- **8px 間距網格**：所有 padding / margin / gap 用 4 / 8 / 12 / 16 / 20 / 24 / 32px
  （Web `--space-1` 至 `--space-8`；Android `4.dp` 倍數）。
- **圓角**：sm 6px（tag）、md 8px（控件）、lg 12px（卡片）、xl 16px（大卡）、
  pill 999px（狀態膠囊、chips、tabs）。
- **狀態膠囊（Status Pills）**：一律 pill 圓角、11–12px 粗體字、左右 padding 8–10px。
  新釋放 = `release` 實底；有位 = `success` 淡底；少量 = `warning` 淡底；
  已滿 = `danger` 淡底。顏色唔可以係唯一訊號，必須同時有文字標籤。
- **控件高度**：38px（Web `--control-height`）；Android 跟 Material 3 預設觸控目標 ≥48dp。
- **陰影**：sm `0 1px 2px`、md `0 4px 14px`、lg `0 8px 24px`，透明度跟色板（見 Web tokens）。

## 字體層級

| 層級 | Web | Android |
|---|---|---|
| 頁面標題 | 20px / 700 | `titleLarge` |
| 卡片標題（場地名） | 16px / 700 | `titleMedium` |
| 內文 | 14px | `bodyMedium` |
| 次要資訊 | 12–13px、`text-muted` | `bodySmall`、`onSurfaceVariant` |
| 標籤 | 11–12px / 600 | `labelMedium` / `labelSmall` |

數字（餘額、時間）一律用 tabular numbers 對齊（Web `font-variant-numeric: tabular-nums`）。

## 元件規則

- **Venue Card（場地卡）**：場地名最大最粗，其次日期＋時段（半粗），
  地區／設施用次要色；右上角放狀態膠囊同收藏星。3 秒內要掃到「邊度、幾時、仲有幾多位」。
  Web 卡片牆桌面多欄、手機單欄；Android 用 `ElevatedCard`，內距 16dp、卡距 8–10dp。
- **篩選列**：Web sticky 玻璃擬態（半透明卡面＋`backdrop-filter: blur(12px)`），
  捲動時保持可見；Android 用 Material 3 頂欄＋篩選 bottom sheet。
- **收藏／常用地區快捷列**：一鍵切換，收藏存 `localStorage`（Web）／本機儲存（Android），
  唔上傳伺服器。
- **載入狀態**：Skeleton shimmer 佔位（卡片形狀、微光掃過），消除版面跳動；
  尊重 `prefers-reduced-motion`，停用 shimmer 同入場動畫。
- **空狀態**：置中標題＋一句說明＋一個行動按鈕（例如「清除篩選」），四邊留白 ≥24px。
- **深色模式**：跟系統 `prefers-color-scheme`（Web）／`isSystemInDarkTheme()`（Android），
  唔好寫死顏色，一律經 token。

## 體積紅線（Web）

`web/index.html` gzip 後必須嚴格低於 **25,600 bytes**（`verification/check_guardrails.py` 強制）。
唔引入任何外部 CSS/JS 框架；新樣式優先重用現有 token 同 class。

## 運動專屬色（Sport Colours）

| 運動 | 色票 | 用途 |
|---|---|---|
| 羽毛球 | `#22D3EE` | sport pill / chip active、標籤 |
| 籃球 | `#FF6B00` | sport pill / chip active、籃球頁強調 |
| 排球 | `#2563EB` | sport pill / chip active、標籤 |
| 網球 | `#A3E635` | sport pill / chip active、標籤 |
| 足球場 | `#00E676` | sport pill / chip active、標籤 |

日期 pill 選中用 `primary` 綠底深字；黃金時段 chip 用 `warning` 琥珀底深字；
場地卡主按鈕「⚡ 前往預訂」用 `primary`，次按鈕「複製空檔」用描邊款。
品牌標誌係綠色 play/search 標記（Web inline SVG、Android launcher / 頂欄一致）。
