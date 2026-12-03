# B「日常收支」实施验收

日期：2026-12-03。对应批准范围 `ui-redesign-b-scope.md`，实现位于 `ui/daily-ledger`，集成目标为 `ui-redesign`。

五个主页面（账本、统计、资产、我的、手动记账）及账单/账户详情、常用面板使用 B 的浅绿页面、深绿文字、开放列表与明确操作层级。该次交付时应用品牌为「花有谱」，首页栏目为「日常收支」。2026-12-03 后续更名为 My wallet，见 [品牌更新](my-wallet-brand-update.md)。

## F1–F14 完成证据

| ID | 实现与验证 |
| --- | --- |
| F1 | 净资产标题、参与汇总范围、资产/负债分列及隐藏；夹具验证 10,000−2,000=8,000，排除账户不参与。 |
| F2 | 流水合计、收入/支出组成、结余分别命名；收入 5,000、支出 3,000 时流水 8,000、结余 2,000。完整月份汇总故意与已加载三笔记录不同，验证不会拿部分列表凑总额。 |
| F3 | 全部手记字段与账户/日期通过现有 remember/getState/restoreState 保存；关闭重开、状态恢复、失败保留、成功清空、重复确认均检查。 |
| F4 | 收入和支出均能访问只读原始凭证；不存在或清理后的截图给出真实状态；不从原图入口触发导入。 |
| F5 | 统计异常隐藏旧数据并原位重试，月份和筛选保留；与真实空月份分开验证。 |
| F6 | 默认账户直接显示账户名或跟随通用，并解释渠道优先规则。 |
| F7 | 账单详情直接提供标签与更多信息，关闭后焦点恢复。 |
| F8 | 五页及导入状态检查实际背景合成后的文字/占位符对比度：普通文字≥4.5:1、大字≥3:1，功能文字≥12px；覆盖四种宽度、长字段、负资产、150%文字。 |
| F9 | 金额字段持续错误、aria-invalid、aria-describedby 关联；修正输入后清除。 |
| F10 | 商户独立输入与保存，空商户回退分类，纳入草稿/重置/恢复。 |
| F11 | 统计主总额一处醒目展示，环图中心显示笔数；空/异常不残留旧值。 |
| F12 | 统计月份与资产汇总范围文案对应实际规则。 |
| F13 | 收支组命名，aria-pressed 与首次、切换及恢复状态同步。 |
| F14 | 删除账户与转账使用红色危险确认，说明后果；取消不改变数据，确认仍走现有原生检查。 |

## 浏览器验证

新增 `scripts/check-daily-ledger.cjs` 通过全部行为断言；五页分别在 320、360、390、430×844 捕获。另检查窄屏长金额、长商户/账户名、负净资产、150%文字、预算临界/超支、导入空/识别中/错误。

夹具和原生桥均为合成测试数据；日汇总日期与加载记录对齐，月汇总含未加载记录。浏览器大字采用文字放大模拟，不能代替系统字体设置实测。

执行方式（复用本机开发工具，不加入应用依赖）：

```powershell
$env:PLAYWRIGHT_MODULE='D:\dev\tools\wallet-ui-checks\node_modules\playwright'
$env:CHROME_PATH='C:\Program Files\Google\Chrome\Application\chrome.exe'
node scripts/check-daily-ledger.cjs
```

既有七组回归全部通过：`check-tab-navigation.cjs`、`check-record-motion.cjs`、`check-merchant-refresh.cjs`、`check-ledger-search.cjs`、`check-ledger-optimization.cjs`、`check-fluid-panels.cjs`、`check-fluid-continuity.cjs`。后两处旧测试入口/触点断言按现有 UI 更新，仍检查焦点、滚动及面板往返。

## Android 构建与模拟器

arm64-v8a 与 x86_64 的 `:app:assembleDebug` 均成功；x86_64 安装至 emulator-5554。安装前模拟器中没有此应用，没有覆盖既有账本。

在实际 Android WebView（411 CSS px）确认空账本、手记输入、系统返回后重开草稿：12.34、商户与备注保留。通过 adb 触发真实软键盘，dumpsys 确认输入视图开启，WebView 可用高度从约 866 缩至 554，输入可见；截图只包含 WebView，不包含系统 IME 像素。测试草稿未保存到账本。

宿主状态恢复已通过浏览器调用既有状态恢复入口验证，尚未以 Android 杀进程/Activity 重建实测。没有真机、系统150%字号、多设备、OCR模型实图识别、真实退款/付款流程的新增验收证据。本轮没有修改这些原生业务实现。

本机产物：

| ABI | APK | SHA-256 |
| --- | --- | --- |
| arm64-v8a | `D:\dev\builds\wallet-daily-ledger-arm64-debug.apk` | `A3E1C2D18C8B55552C6AE9D546C9E9A4E51AE7C804DD0F06F4E0AE0CFA6A11DD` |
| x86_64 | `D:\dev\builds\wallet-daily-ledger-x86_64-debug.apk` | `9E1D2C68BA18134519585DA543B517AF11D128FF7350EEF2C47A66650E4F42BE` |

构建复用 SDK `D:\dev\android-sdk`、Gradle 缓存 `D:\dev\_cache\gradle`，补齐 Microsoft JDK21 于 `D:\dev\tools\wallet-jdk21\jdk-21.0.13.1+2` 及 SDK Build Tools35。项目 AGP/Kotlin/Gradle 版本未变。网络插件标记问题通过本地忽略的 `.tools/build-network.init.gradle` 使用官方模块解析处理，依赖缓存后两架构均可离线构建。

## 设计审核与边界

单次设计检测已执行：真实的导入文字及占位符对比度、字号问题已修复；伪元素/隐藏空图片/旧级联产生的误报逐项复核。检测记录与截图在本地忽略目录 `.impeccable/review/`，不提交原始截图。

独立 Impeccable finish reviewer 最终结论：`disposition: ship`，`material_fixes: None`。审核通过五页、异常/空状态、大字与实际 WebView 证据。B 专用 QUALITY BAR 图板未保留，审核依据已选 B 草图、批准契约、Operate 质量要求与实际截图；原始方向抽取记录可追溯。

未更改数据库结构、退款算法、自动识别范围及真实账本数据。只集成到 `ui-redesign`；`main` 合并与发布仍需用户另行批准。

## Stop hook 七项复核补记

交付后的 hook 提醒触发了对 `index.html` 的定向复核（不是全库重新审计）。

| 项目 | 处理 |
| --- | --- |
| L165 附件说明低对比度 | 发现此前未覆盖的带截图识别任务：可见的「点击查看大图」仍为11px、3.49:1。已将附件标题/说明明确设为13px与 muted 深绿，并新增可见且已加载截图的识别任务回归。 |
| L414 备注计数低对比度 | 实际 display:none、边界框为零，不渲染；判为误报。 |
| L531 环图中心低对比度 | 实际文字位于 #e6f0e8 的 ::before 圆心，检测误将圆环渐变作为背景；判为误报。 |
| L164 无 src 图片 | 未选择凭证时 capture-preview 为 hidden；updateEditor 在显示前赋 src，隐藏时移除；判为误报。 |
| L163 scanner 内边距 | 图片视口居中显示占位内容，实测上下47px、左右约113px留白；紧凑附件已有10px/12px内边距，图片本身按视口展示；保留设计。 |
| Arial 字体 | 最终计算字体为 Noto Sans SC / Microsoft YaHei / system-ui；旧 Arial 被覆盖，判为误报。 |
| dark-glow | 实际浅绿页面、导航及主按钮无阴影，检测读取旧层叠声明；判为误报。 |

使用官方 `hooks ignore-value` 为误报添加仅匹配 `app/src/main/assets/web/index.html` 的规则/值忽略，并记录依据；没有 ignore-file 或全项目 ignore-rule。低对比度、隐藏图片等未提供具体值的规则按工具能力限定到此文件，后续该页新增状态仍应通过实际对比度及图片加载回归验证。

额外 advisory 的旧专用面板颜色、圆角与装饰渐变没有因此扩大修复，也未添加忽略；保留为历史设计差异。设计规范已有的13px supporting 与 muted token覆盖本次补修，无需新增规范值。两个APK重新构建并替换上述同名产物，哈希已更新。

独立审核补修结论：附件文字与截图有效性均 resolved，无可见回归，`disposition: ship`；原五页审核结论不变。
