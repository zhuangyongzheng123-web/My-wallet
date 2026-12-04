---
name: My wallet
description: B「日常收支」· 固定中文的 Android 本地账本界面
colors:
  primary: "#236848"
  ink: "#173e31"
  muted: "#506b5d"
  page: "#f8fbf8"
  surface: "#ffffff"
  soft: "#e6f0e8"
  summary: "#dcebd6"
  line: "#dce8df"
  summary-ink: "#365b43"
  summary-line: "#bdd1b8"
  danger: "#9d332d"
  field-error: "#963724"
  stats-error: "#87351f"
  stats-error-wash: "#f8e8e2"
  budget-over: "#843e24"
  budget-over-fill: "#9e4929"
typography:
  body:
    fontFamily: '"Noto Sans SC", "Microsoft YaHei", system-ui, sans-serif'
    lineHeight: 1.5
  headline:
    fontSize: "26px"
    fontWeight: 700
    letterSpacing: "0px"
  summary-amount:
    fontSize: "clamp(28px, 8.7vw, 38px)"
    fontWeight: 700
    lineHeight: 1.35
    letterSpacing: "-0.03em"
  total-amount:
    fontSize: "34px"
  manual-amount:
    fontSize: "40px"
    letterSpacing: "-0.03em"
  record-name:
    fontSize: "15px"
    fontWeight: 600
  ledger-amount:
    fontSize: "16px"
    fontWeight: 650
    letterSpacing: "-0.02em"
  supporting:
    fontSize: "13px"
  metadata:
    fontSize: "12px"
rounded:
  filter-inner: "9px"
  key: "10px"
  control: "12px"
  add: "14px"
  surface: "16px"
spacing:
  gap-sm: "8px"
  gap-md: "12px"
  gap-lg: "16px"
  inset: "20px"
  page-inline: "22px"
  page-top: "26px"
components:
  button-primary:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.surface}"
    rounded: "{rounded.control}"
    padding: "11px 18px"
    height: "48px"
  button-danger:
    backgroundColor: "{colors.danger}"
    textColor: "{colors.surface}"
    rounded: "{rounded.control}"
    padding: "10px 18px"
    height: "48px"
  summary-card:
    backgroundColor: "{colors.summary}"
    textColor: "{colors.ink}"
    rounded: "{rounded.surface}"
    padding: "22px 20px 12px"
  analysis-card:
    backgroundColor: "{colors.soft}"
    rounded: "{rounded.surface}"
    padding: "20px"
  merchant-input:
    backgroundColor: "transparent"
    textColor: "{colors.ink}"
    padding: "8px 0"
    height: "36px"
  category-selected:
    backgroundColor: "{colors.soft}"
    textColor: "{colors.primary}"
    rounded: "{rounded.control}"
  source-badge:
    backgroundColor: "{colors.soft}"
    textColor: "{colors.primary}"
    padding: "2px 7px"
  nav-item:
    textColor: "{colors.muted}"
  nav-item-active:
    textColor: "{colors.primary}"
---

# Design System: My wallet

## Overview

**Creative North Star: "日常收支 · The Everyday Ledger"**

B「日常收支」以浅绿纸面、深绿文字和开放的单线列表，呈现一个可以随手翻阅、逐笔核对的家庭账本。主金额、商户、月份和账户各有清楚的位置；淡色汇总面承接整月信息，深绿操作帮助继续记账和查看。产品名称为「My wallet」，上游来源与归属见 NOTICE.md。

界面服务固定中文的 Android WebView，本地字体与本地图标随包使用；账单与凭证来自本机。层次主要由留白、底色和分隔线建立，底部面板容纳补记、详情和选择；不把浏览器演示数字写成产品事实。主页面与常用面板采用 B 主题，较早的专用表单仍有自己的字号、圆角与聚焦规则，新增界面按实际角色复用。

**Key Characteristics:**

- 浅绿页面、深绿主字与操作色，白色和淡绿面承接内容
- 主列表开放排列、单线分隔，金额使用等宽数字
- 金额按摘要、统计、手记和详情角色设置，长内容允许换行或缩小
- 固定五入口与底部面板，当前状态同时借助文字、下划线或边框表达
- 中文口语说明真实范围，失败、空值与危险操作分别呈现

## Colors

绿色带着纸面的安静感，深浅差异承担阅读与操作层级。上方 frontmatter 是这些已复用颜色的机器可读依据；本节说明用法。

### Primary

- **沉稳叶绿**（primary）：主操作、底部中央添加、选中控件和来源状态文字。
- **淡叶面**（soft）与 **收支汇总绿**（summary）：前者用于统计、手记和附件承托，后者用于首页汇总与净资产概览。它们可以与深绿按钮同屏出现。

### Secondary

- **危险深红**（danger）：删除账单、账户和转账的最终确认；详情行内删除采用透明底深红字。
- **校验砖红**（field-error）：手记金额持续错误说明与无效字段描边。
- **读取失败棕红**（stats-error / stats-error-wash）：统计读取失败与原位重试。
- **超支赭色**（budget-over / budget-over-fill）：预算超支文字和进度，仍显示“已超”等说明。

### Neutral

- **纸面浅绿**（page）：主页面、底部导航和常用面板背景。
- **深绿墨**（ink）：标题、金额和重要正文；**草木次级墨**（muted）：说明、图例、时间与元信息。
- **白色内容面**（surface）：普通卡片与数字键。
- **细叶分隔**（line）：开放列表、导航上缘和边框；**汇总次级墨 / 汇总分隔**（summary-ink / summary-line）用于更深的汇总底。

**The State Has Words Rule.** 选中、超支、失败和危险状态保留文字或形状提示，不只改变颜色。

渠道、银行及商户身份素材和统计分类图仍可保留自己的颜色。颜色表不是所有历史专用样式的枚举；未列出的旧值不因此成为新增页面的默认配色。

## Typography

**Display / Body Font:** 本地中文系统栈，见 body token；不加载远程字体。正文继承该栈，图标保留随包图标库与已有内联 SVG。

**Character:** 数字清楚、中文自然，字号依信息角色变化。页面标题并不与全部面板标题共用一个字号；输入金额、账单详情和资产金额也有自己的适配规则。

### Hierarchy

- **Headline**：主页面标题（26px，700），窄于等于 370px 的标题（24px）。
- **Summary amount**：首页主数采用响应字号、字重与行高，见 summary-amount token；小数辅助部分（21px），次级金额（19px，650）。
- **Total amount**：统计与净资产主数（34px）；净资产长金额另降至（22px）。
- **Manual amount**：手记（40px），窄屏（34px）；账单详情保留自己的自适应金额，不强改为手记字号。
- **Body / label**：商户名（15px，600），列表金额（16px，650）；说明与图例常用（13px），来源和行内元信息（12px）。这些是常用角色，不是全站正文硬性最小值声明。

**The Money Has Context Rule.** 金额随其角色确定字号和对齐；列表金额右对齐，主汇总与输入金额遵循各自布局，并保留负号和小数。

按钮、输入和选择器启用等宽数字；列表与金额类的既有规则也保留等宽数字。全局正文行高（1.5），具体控件和详情可覆盖。

## Layout

Android WebView 中使用单列纵向滚动。常规主页面留白为上（26px）、左右（22px）、底部（108px）；手记左右（20px）。宽度至 370px 时主页面左右收至（16px），手记左右收至（12px）。具体页面编排与验收范围见 docs/ui-redesign-b-direction.md 和 docs/ui-redesign-b-scope.md。

底部导航保留首页、统计、添加记账、资产、我的五个入口；普通竖屏高度（86px），包含底部安全区域处理。内容行优先使用单线分隔；账本记录最小高（76px），图标通常（42px），窄屏（36px）。间距主要复用（8 / 12 / 16 / 20px），页面之间不必套同一张卡片。

普通竖屏内容与面板沿用（560px）最大宽度；旧横屏规则允许页面和导航（700px），部分详情与选择面板（650px）。B 主题覆盖了其中一部分高度与留白，不能将横屏值作为全局容器承诺。大字体通过 large-text 类调整：首页次级数改单列，记录信息分行，统计图纵向排布，手记分类改为三列。长金额、商户与账户名称依容器换行或自适应缩小。

## Elevation & Depth

主页面、常用卡片、资产账户行、导航和 B 主题面板在静止时去除装饰阴影。白面、淡绿面、细线和遮罩表达深度，常用面板取消背景模糊。撤销条、提示和部分旧弹层仍有各自的反馈阴影，不能据此宣称全应用没有阴影。

### Shadow Vocabulary

- **Undo feedback**（box-shadow: 0 6px 22px #163b3020）：已有删除撤销条的浮层辨识；不扩展成普通卡片阴影。

**The Tonal Surface Rule.** 主页面与常用内容卡靠底色、留白和细线分层，不以装饰阴影制造卡片层级。

面板保留既有展开收起行为；按钮轻量按压反馈，预算进度采用（700ms，cubic-bezier(.16,1,.3,1)）。减少动态效果时移除过渡和动画，预算也检查宿主减少动态设置；本节记录行为，不把任一动画时长升级为统一动效规范。

## Shapes

主汇总、分析面和常用卡片是温和圆角（16px）；主操作、分类选择和附件常用（12px）；数字键与账户日期小控件（10px），中央添加按钮（14px）。面板上缘（16px 16px 0 0），主列表不包圆角卡片。分段容器（12px），内部按钮（9px）；手记方向的旧高优先级圆角保留，不把普通分段尺寸硬套给它。

圆角随角色改变。来源小标签、开关、商户图和各专用表单可能沿用不同轮廓，不能以“全站 12–16px”覆盖所有既有组件。

## Components

### Buttons

清楚、稳当的实色操作。button-primary token 对应常用基础主操作：深绿、白字、温和圆角，48px 是最小高度而非锁死高度。账单详情动作区显式复用 B 主色；手记保存键独立为（15px）文字，可占多行键盘单元。危险最终确认使用深红、白字；行内删除保留透明底与细边。

按下反馈使用亮度变化，禁用使用透明度并保留 disabled。全局 focus-visible 是绿色（2px）外框、外偏移（3px）；较早 button / input / select 和专用输入的高优先级聚焦样式可能覆盖它，应以实际控件为准。不存在统一新增的 hover 抬升规则。

### Chips

来源与待报销标签用淡叶底、深绿字（12px），小幅内边距；它们是信息标签，不自动等同于按钮。手记分类使用图标、名称和可见边框，选中同时呈现淡底、深边与加粗，并同步 aria-pressed。

### Cards / Containers

普通白卡（16px）无装饰阴影；统计分析用淡叶面与（20px）内边距，首页汇总用收支汇总绿和不同上下内边距。账户、交易与排行保持开放单线行。frontmatter 的 height 用于预览时，应理解为对应控件的最小高度；卡片随内容增长。

### Inputs / Fields

手记商户采用透明底、行内标签与（14px）输入字，当前最小高（36px），并非所有字段均为 48px。手记备注有自己的较紧凑高度。账户编辑器与月份选择仍沿用专用字段样式，不虚构统一白底或统一描边。金额校验在字段旁持续显示具体错误，以 aria-invalid 与 aria-describedby 关联；正确后清除。手记关闭保留草稿，显式清空与成功保存才重置。

### Navigation

浅绿底、顶部分隔、无模糊与阴影。常规文字（12px），未选中用次级墨，选中深绿加粗并带底线；状态同步 aria-current。中央添加用深绿圆角方形（48px），随包图标，不以字符模拟图标。详情与手记使用底部面板，打开、关闭保留焦点保护与返回行为。

### Summary & Feedback

摘要金额说明当前月份与收支方向，统计“全部”以上方大字号显示结余，下方单列收支流水合计与收入、支出组成；环图中心承担笔数或口径。资产主数称净资产，并保留总资产、总负债与参与范围。预算呈现未设置、剩余、接近限额、已超等文字，不能只看进度颜色。统计错误保留月份与筛选，并在原位提供重试。详情的“标签与更多信息”和原始截图入口可见，凭证状态按本机真实内容呈现。

## Do's and Don'ts

### Do:

- **Do** 用浅绿页面、深绿文字和操作色延续 B「日常收支」方向。
- **Do** 按金额的实际角色选取字号，保留等宽数字、负号与长金额的容纳方式。
- **Do** 用单线列表和淡色汇总面区分信息，给中文长名称和大字体留出换行空间。
- **Do** 在选中、校验失败、统计读取失败和危险确认中保留明确文字与可见状态。
- **Do** 复用本地字体、图标、原生桥与底部面板的焦点返回行为。

### Don't:

- **Don't** 用绿色主操作样式代替深红危险确认。
- **Don't** 将统计读取失败画成成功读取的零值，或让无凭证记录显示假预览。
- **Don't** 把某个页面金额的字号、卡片圆角或触点尺寸推成所有组件的统一数值。
- **Don't** 引入联网字体、图片或外部服务来实现视觉效果。
- **Don't** 把演示金额、识别准确率或尚未验证的原生表现写成产品承诺。

## Application Identity

产品名为 My wallet。启动图标使用深绿底（#173E31）、浅绿钱包（#E5F0DC）、M 标记与叶绿搭扣（#B7D69A），矢量母版见 `.github/branding/my-wallet-icon.svg`；Android 提供自适应、单色主题与通知图标。旧品牌素材仅在 upstream 归档与来源说明中保留。

## Statement Import

「账单与备份」直接列明微信 XLSX、支付宝 CSV、通用 CSV 与钱迹。文件检查后复用原生 `MintDialog` 预览：先显示总笔数与可入账笔数，再显示待确认、重复、跳过、冲突和无效数量。待确认样例明确标注，缺少金额或方向时写“待核对”，不以零金额代替缺失信息。

处理明细使用原生文字列表，保留原始文件行号和原因，每页最多 100 条，可前后翻页返回预览。金额、商户和原因均可换行，沿用现有原生弹窗样式。主操作说明导入总数及是否包含待确认；没有可导入记录时只提供关闭。说明中明确待确认不计收支、历史导入不调整当前余额、冲突保留原账单。
