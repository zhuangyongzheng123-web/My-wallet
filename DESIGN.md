---
name: 花有谱 · Huayoupu
description: 支付后自动记账的本地账本（Android WebView 内运行的中文单页界面）
colors:
  mint: "#279e80"
  mint-deep: "#238f76"
  mint-bright: "#41b99a"
  mint-wash: "#e1f3ee"
  ink: "#101421"
  ink-soft: "#25313d"
  muted: "#818ba0"
  muted-soft: "#8791a5"
  page: "#f4f6fa"
  surface: "#ffffffd9"
  surface-quiet: "#ffffffbd"
  line: "#edf1f4"
  line-strong: "#e0e6f0"
  danger: "#c74754"
  danger-wash: "#fff9fa"
  info: "#3269ff"
  amber: "#f88a28"
typography:
  display:
    fontFamily: 'Arial, "Noto Sans SC", "Microsoft YaHei", sans-serif'
    fontSize: "46px"
    fontWeight: 700
    lineHeight: 1.1
    letterSpacing: "-1.4px"
  headline:
    fontFamily: 'Arial, "Noto Sans SC", "Microsoft YaHei", sans-serif'
    fontSize: "31px"
    fontWeight: 800
    lineHeight: 1.2
    letterSpacing: "1px"
  title:
    fontFamily: 'Arial, "Noto Sans SC", "Microsoft YaHei", sans-serif'
    fontSize: "21px"
    fontWeight: 600
    lineHeight: 1.3
    letterSpacing: "0px"
  body:
    fontFamily: 'Arial, "Noto Sans SC", "Microsoft YaHei", sans-serif'
    fontSize: "15px"
    fontWeight: 400
    lineHeight: 1.6
    letterSpacing: "0px"
  label:
    fontFamily: 'Arial, "Noto Sans SC", "Microsoft YaHei", sans-serif'
    fontSize: "12px"
    fontWeight: 500
    lineHeight: 1.4
    letterSpacing: "0px"
  caption:
    fontFamily: 'Arial, "Noto Sans SC", "Microsoft YaHei", sans-serif'
    fontSize: "10px"
    fontWeight: 500
    lineHeight: 1.5
    letterSpacing: "0.2px"
rounded:
  xs: "5px"
  sm: "10px"
  md: "13px"
  lg: "16px"
  xl: "20px"
  sheet: "28px"
  nav: "30px"
  pill: "999px"
spacing:
  2xs: "4px"
  xs: "6px"
  sm: "8px"
  md: "12px"
  lg: "16px"
  xl: "20px"
  2xl: "24px"
components:
  button-primary:
    backgroundColor: "{colors.mint}"
    textColor: "#ffffff"
    rounded: "{rounded.pill}"
    padding: "15px 12px"
    height: "48px"
  button-secondary:
    backgroundColor: "#edf1f6"
    textColor: "{colors.ink-soft}"
    rounded: "{rounded.pill}"
    padding: "15px 12px"
    height: "48px"
  button-danger:
    backgroundColor: "{colors.danger}"
    textColor: "#ffffff"
    rounded: "{rounded.lg}"
    padding: "12px"
    height: "48px"
  fab:
    backgroundColor: "{colors.mint}"
    textColor: "#ffffff"
    rounded: "{rounded.pill}"
    size: "56px"
  card:
    backgroundColor: "{colors.surface}"
    rounded: "{rounded.xl}"
    padding: "18px 20px"
  summary-card:
    backgroundColor: "{colors.mint-wash}"
    rounded: "{rounded.xl}"
    padding: "18px 20px"
    height: "128px"
  input:
    backgroundColor: "#f8fafc"
    textColor: "{colors.ink-soft}"
    rounded: "{rounded.sm}"
    padding: "12px"
    height: "44px"
  chip:
    backgroundColor: "{colors.mint-wash}"
    textColor: "{colors.mint-deep}"
    rounded: "{rounded.md}"
    padding: "10px 12px"
    height: "44px"
  transaction-row:
    backgroundColor: "#ffffff"
    textColor: "{colors.ink}"
    padding: "10px 0"
    height: "64px"
  nav-item:
    textColor: "{colors.muted}"
    rounded: "{rounded.lg}"
    size: "48px"
---

# Design System: 花有谱 · Huayoupu

## Overview

**Creative North Star: "薄荷收支 · The Mint Ledger"**

这套系统的情绪是"月底翻账不焦虑"。它不模仿银行，也不装作社交软件：底色是一层极淡的冷灰蓝（#f4f6fa），上面浮着半透明的白卡片，薄荷绿（#279e80）负责传达"这笔已经记好了、这个月还稳"。界面把注意力留给数字和商户名，颜色只负责一件事——告诉家人钱是清楚的。

信息密度偏高但层级强硬：标题 31px 起，行内正文回到 15px，元信息压到 11–12px；金额永远比同屏其他字大三档，并且永远等宽对齐。卡片之间几乎不用阴影分隔，靠底色差、1px 弱分隔线和 20px 圆角切出层次。所有控件按单手拇指设计，最小可点区域 44–48px。

这套系统天生是"机器在替你记账"的外壳：它必须让一条自动记录看起来可信（来源标签、商户图标、原始截图），也必须让补录和改错足够快（底部抽屉、数字键盘、左滑撤销）。装饰性表达让位给核对效率。

**Key Characteristics:**
- 安心薄荷：绿色只用于成功、正向、已入账与预算安全区
- 半透明白卡片浮在冷灰蓝底上，20px 圆角，几乎无阴影
- 金额等宽对齐，字号跨三档（17 / 33 / 46px）
- 单手优先：底部 82px 固定导航 + 中央 FAB，主操作不高于拇指区
- 中文口语化文案，系统词能换就换

## Colors

冷灰蓝底 + 半透明白 + 一档薄荷绿；语义色只在危险与渠道标识出现。

### Primary
- **安心薄荷 Mint** (#279e80)：正向金额、已自动入账、预算安全、主按钮与 FAB 的基色。它表示"这笔没问题"，不表示"点这里"——点击态靠位置和形状表达。
- **深薄荷 Mint Deep** (#238f76)：绿色底上的文字、预算条填充、待报销/来源标签的字色。
- **亮薄荷 Mint Bright** (#41b99a)：仅用于渐变端（`linear-gradient(120deg,#41b99a,#2aa889)`）与统计页选中段。
- **薄荷洗 Mint Wash** (#e1f3ee)：余额摘要卡、来源标签底、选中分类的淡底。

### Neutral
- **墨 Ink** (#101421)：主标题、金额、正文正文级文字。
- **软墨 Ink Soft** (#25313d)：表单输入值、卡片内二级标题。
- **次级灰 Muted** (#818ba0)：说明文字、时间、分类名等元信息。
- **浅灰 Muted Soft** (#8791a5)：更弱的说明、空状态。
- **页面底 Page** (#f4f6fa)：`body.native-app` 背景，全屏唯一底色。
- **卡面 Surface** (#ffffffd9)：常规卡片；更弱的 **Surface Quiet** (#ffffffbd) 用于识别中条目与内嵌卡片。
- **分隔 Line** (#edf1f4)：列表行、设置行分隔；**Line Strong** (#e0e6f0) 用于输入框描边。

### Semantic
- **危险红 Danger** (#c74754)：删除、左滑删除底、错误字段描边（`0 0 0 2px #d5727d`）。
- **危险洗 Danger Wash** (#fff9fa)：删除按钮底、危险说明块。
- **信息蓝 Info** (#3269ff)：微信/支付宝渠道分类图标渐变端，不做文字色。
- **提示橙 Amber** (#f88a28)：餐饮类分类图标渐变端，不做文字色。

### Named Rules
**The Reassurance Rule.** 绿色出现的地方必须对应"钱是清楚的"这一层含义——已入账、预算安全、正向金额、成功回执。纯装饰、纯强调不要用绿。

**The One Green Intent Rule.** 一屏只允许一个绿色主意图：余额卡已经铺了薄荷洗，主按钮就不再抢绿；反向亦然。

## Typography

**Display Font:** Arial（回退 `Noto Sans SC`、`Microsoft YaHei`、`PingFang SC`）
**Body Font:** 同上，单一字体家族

**Character:** 系统自带无衬线，不加载任何外链字体。它不追求个性，追求在 5 英寸屏上"数字一眼读得出、中文不糊"。字重跨度从 400 到 800，靠字重而不是靠颜色制造层级。

### Hierarchy
- **Display** (700, 46px, 1.1, -1.4px)：资产总额、记账结果卡片大金额。全屏最大字，只出现在"这是多少钱"的位置。
- **Headline** (800, 31px, 1.2, 1px)：页面标题（首页、设置页）。设置页收窄到 29px，窄屏降到 28px。
- **Title** (600, 21px, 1.3)：抽屉/导入页标题；卡片标题 19–20px。
- **Body** (400, 15px, 1.6)：行内正文、设置说明 11–13px 下探；商户名 15–16px 并加 500。
- **Label** (500, 12px, 1.4)：时间、分类、计数、次级说明；标签胶囊 10px。
- **Caption** (500, 10px, 1.5)：脚注、`settings-footnote`、图片说明。

### Named Rules
**The Tabular Money Rule.** 任何金额都带 `font-variant-numeric: tabular-nums`，且右对齐。数字列不对齐等于账本不可核对。

**The Three-Step Amount Rule.** 金额只允许三档：行内 17px、摘要 33px、总额 46px。任何介于其间的金额字号都是意外。

## Layout

单列，居中，容器 `max-width: 560px`（横屏 700px），页面内边距 `24px 14px 110px`；底部固定导航高 82px、顶角 30px 圆角、同样 560px 宽，为拇指区留出全部主操作。

- 列表行用显式网格：`36px | minmax(0,1fr) | auto | 8px`（图标 / 名称 / 金额 / 箭头），行最小高 64px。
- 次级信息（时间、分类、标签）落在名称下方的同一 `meta` 区域，横向不换行，超长省略。
- 断点：380px 收窄间距与字号；360/350px 进一步压；横屏切 700px 容器并让图表居中；`min-height: 820px` 时才放大分类格。
- 底部抽屉：`max-width: 560px`，`max-height: 88%`（记账详情面板 92%），顶角 24–28px，可滚动，遮罩 `#23394c55`。
- 触控目标不小于 44px；开关本体 43×27px 但用 `:before` 扩到 49×49px 命中区。

### Named Rules
**The Thumb-First Rule.** 高频动作（记一笔、切收支、确认保存）必须在屏幕下半部；顶部只放标题、月份与搜索。

## Elevation & Depth

默认是平的。层次由底色差（#f4f6fa → 半透明白）和 1px 弱分隔线建立，阴影只在"浮起来的东西"上出现：FAB、底部导航上缘、撤销条、下拉层、账户卡。页面容器本身的投影在原生壳里被显式关掉（`.native-app .app { box-shadow: none }`）。

### Shadow Vocabulary
- **FAB 抬起** (`0 7px 15px #318c7938`)：中央记一笔按钮。
- **导航上缘** (`0 -8px 25px rgba(239,243,249,.22)`)：底部导航与内容的分界，几乎只是光晕。
- **撤销条** (`0 6px 22px #163b3020`)：删除后的底部撤销提示。
- **弹出层** (`0 6px 24px #294d4033`)：统计页筛选、下拉面板。
- **账户卡** (`0 5px 18px #345e5210`)：资产页卡片唯一的立体感。
- **聚焦环** (`0 0 0 2px #279e8010` / 错误 `0 0 0 2px #d5727d`)：输入聚焦与校验失败。

### Named Rules
**The Flat-Surface Rule.** 内容卡片在静止状态下不加阴影。阴影代表"这层浮在页面上"，不代表"这张卡很好看"。

## Shapes

圆角是主要的形式语言，且随层级递增：小控件 10–13px，输入与胶囊按钮 16px，卡片 20px，抽屉 24–28px，导航条顶角 30px。圆形专供图标与头像（36–49px，`border-radius: 50%`）。

分类图标是这套系统最有辨识度的形状：圆形底 + 135° 双色渐变（薄荷 / 蓝 / 橙 / 紫 / 棕五套），无描边，白字初始化；商户 Logo 进入同一圆形但改为白底、内缩 3px、去掉渐变。

## Components

### Buttons
- **Shape:** 胶囊（`border-radius: 25px`；抽屉内动作行 20px；破坏性按钮 16px 方一点）
- **Primary:** 薄荷渐变 `linear-gradient(120deg,#41b99a,#2aa889)` + 白字，`padding: 15px 12px`，最小高 48px；设置页的参考主按钮用纯 `#279e80`。
- **Secondary:** `#edf1f6` 底 + 软墨字，与主按钮同尺寸并排。
- **Danger:** `#c74754` 底白字（`sheet-actions > .danger`）；行内的删除改为白底 + 红字 + 红描边（`#fff2f3` / `#b23c4d` / `#efd5db`），避免整块红色在列表里过响。
- **Hover / Focus / Pressed:** 无 hover（触屏）；按下 `filter: brightness(.96)`；`focus-visible` 统一 `outline: 2px solid #28a98b; outline-offset: 3px`。

### Chips
- **Style:** 薄荷洗底 + 深薄荷字，13px 圆角，`padding: 10px 12px`，最小高 44px；时间胶囊换成 `#edf0f4` 底 + `#596878` 字以区别于分类。
- **State:** 选中靠底色加深（分类选中 `linear-gradient(135deg,#d0f1e7,#b6e4d8)` + `#35aa8d` 字 + 轻投影），不加描边。

### Cards / Containers
- **Corner Style:** 20px 圆角
- **Background:** `#ffffffd9`；余额摘要卡用 `#e3f3ef`（薄荷洗），确认卡片用 `#fafcfd`/`#f8fafb`
- **Shadow Strategy:** 见 Elevation——静止无阴影
- **Border:** 分隔线代替边框（`#edf1f4`），输入框才有描边
- **Internal Padding:** 18–20px（摘要卡）、17px（统计卡）、14–15px（列表卡）

### Inputs / Fields
- **Style:** 表单行不画框，只用 1px 下分隔线（`#eff2f4`）；独立输入框 `#f8fafc` 底 + `#e0e6ec` 描边 + 10px 圆角
- **Focus:** 金额输入用 `inset 0 -2px 0 #27876c`（底部一条薄荷线），搜索框用 `0 0 0 2px #279e8010` 柔光；聚焦行整体给 `#f0f6f4` 底
- **Error / Disabled:** 错误字段 `box-shadow: 0 0 0 2px #d5727d`；禁用态统一 `opacity: .45`（按钮）/`.48`（抽屉动作）

### Navigation
- **Style:** 底部固定条，白底，顶角 30px，五个入口（账本 / 统计 / 记一笔 / 资产 / 我的），图标 22px + 文字 10–11px，未选中 `#818ba0`、选中薄荷；中央 FAB 凸出 8px 并带渐变。
- **States:** 选中态靠颜色与字重，不做背景块；`aria-current` 标记当前页。

### Transaction Row（记账行）
名称 15px/500 + 元信息 12px（时间 · 分类 · 来源标签），金额 17px/500 等宽右对齐，图标 36px 圆；左滑 80px 露出 `#c74754` 删除区，删除后出带倒计时的撤销条。识别中的条目替换图标为薄荷 spinner，整行弱化成 `#ffffffbd`。

### Summary Card（余额摘要卡）
高 128px，薄荷洗底，左侧"本月支出 + 33px 金额 + 预算文案"，右侧 58px 高迷你柱状图（5px 宽柱、`#91c8ba`，每三根一根 `#36a78e`）。它是首页唯一的整块绿色区域。

### Category Icon（分类图标）
36–49px 圆形，五套 135° 渐变（薄荷 `#59bda4→#238f76`、蓝 `#70b2ff→#3269ff`、橙 `#ffb260→#f88a28`、紫 `#9c8aff→#6355ed`、棕 `#d5ae86→#9b754f`）；无渐变版本用五组淡底/深字（`category-tone-0..4`），用于标签与统计小圆。

## Do's and Don'ts

### Do:
- **Do** 把金额设成三档之一（17 / 33 / 46px）并加 `tabular-nums`。
- **Do** 用 20px 圆角卡片 + 1px 弱分隔线建立层次，静止状态不加阴影。
- **Do** 把绿色留给"钱是清楚的"：正向金额、已入账、预算安全、主操作。
- **Do** 让每个可点元素至少 44px 高，并把主操作放在屏幕下半部。
- **Do** 用口语中文写按钮和说明（"记一笔"、"这笔没记上？摇一摇"），不用"提交/确定"这类系统词堆叠。

### Don't:
- **Don't** 在同一屏放两个绿色主意图（余额卡 + 绿色主按钮同时抢眼）。
- **Don't** 用阴影表达"卡片好看"；阴影只表示层级悬浮。
- **Don't** 引入外链字体、图标字体包或网络图片；图标用本地字体图标或内联 SVG。
- **Don't** 用纯红整块表达行内删除；列表里的破坏操作要收敛成白底红字。
- **Don't** 给金额用非等宽数字、居中对齐或带小数以外的装饰符号。
