# B「日常收支」实施验收

日期：2026-12-03。对应批准范围 `ui-redesign-b-scope.md`，实现位于 `ui/daily-ledger`，集成目标为 `ui-redesign`。

五个主页面（账本、统计、资产、我的、手动记账）及账单/账户详情、常用面板使用 B 的浅绿页面、深绿文字、开放列表与明确操作层级。应用品牌仍为「花有谱」，首页栏目为「日常收支」。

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
| arm64-v8a | `D:\dev\builds\wallet-daily-ledger-arm64-debug.apk` | `E459379515470D788A8B978F12BB58EB112710E8C0ED7CF2F0CB39BA8CC260FE` |
| x86_64 | `D:\dev\builds\wallet-daily-ledger-x86_64-debug.apk` | `CAC8F68D36D61103E461B7593964BE1197B6A56887569C26739061FE99AA9175` |

构建复用 SDK `D:\dev\android-sdk`、Gradle 缓存 `D:\dev\_cache\gradle`，补齐 Microsoft JDK21 于 `D:\dev\tools\wallet-jdk21\jdk-21.0.13.1+2` 及 SDK Build Tools35。项目 AGP/Kotlin/Gradle 版本未变。网络插件标记问题通过本地忽略的 `.tools/build-network.init.gradle` 使用官方模块解析处理，依赖缓存后两架构均可离线构建。

## 设计审核与边界

单次设计检测已执行：真实的导入文字及占位符对比度、字号问题已修复；伪元素/隐藏空图片/旧级联产生的误报逐项复核。检测记录与截图在本地忽略目录 `.impeccable/review/`，不提交原始截图。

独立 Impeccable finish reviewer 最终结论：`disposition: ship`，`material_fixes: None`。审核通过五页、异常/空状态、大字与实际 WebView 证据。B 专用 QUALITY BAR 图板未保留，审核依据已选 B 草图、批准契约、Operate 质量要求与实际截图；原始方向抽取记录可追溯。

未更改数据库结构、退款算法、自动识别范围及真实账本数据。只集成到 `ui-redesign`；`main` 合并与发布仍需用户另行批准。
