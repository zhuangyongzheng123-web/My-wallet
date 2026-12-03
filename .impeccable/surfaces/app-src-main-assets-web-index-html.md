---
version: 1
slug: "app-src-main-assets-web-index-html"
primary_target: "app/src/main/assets/web/index.html"
related_targets: []
---

# B「日常收支」实施契约

用户选择：B；2026-12-03 明确同轮解决 F1–F14 并开始实施。模式：Operate。代码主导实现；参考为已选决策草图，无逐像素复刻要求。用户选择优先。

## THESIS
一眼核对本月花了多少、收入与结余，下一步直接记账或查记录。

## OWN-WORLD
浅绿 #f8fbf8 页面、深绿 #173e31 字、#236848 操作，#dcebd6 汇总。开放留白与单线列表，系统中文字体，金额等宽。

## STORY
账本：标题与搜索 → 月份 → 支出/收入主数 → 另一方向与结余 → 每日趋势 → 预算 → 记录列表；固定五入口。统计明确筛选口径，资产明确净值与账户范围。

## FIRST VIEWPORT
390×844：月份、整月汇总、预算与首批记录；详情/手记沿用原生桥和有焦点保护的底部面板。

## FORM
seed:84311517abf9dab8；来源为原方向抽取记录（本地 review/roll.json）。
五主页面共用浅绿底、12–16px 圆角、48px 常用触点；选中态同时加形状/文字，危险确认用深红。图标复用本地库，零联网资源。

## FINISH
以 docs/ui-redesign-b-scope.md 验收全部 14 项；覆盖 320/360/390/430、大字、长字段、空/失败。浏览器行为回归与实际截图，Android assembleDebug；原生未实测项目如实记录。不更改金额算法、数据库和自动识别范围。
