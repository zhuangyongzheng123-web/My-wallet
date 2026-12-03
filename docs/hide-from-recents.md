# 从最近任务列表隐藏

分支：`ui/hide-from-recents`，基于 `ui-redesign`，默认关闭。

## 官方 API 与项目适用性

2026-12-03 直接读取 Android 官方文档核对：

- [AppTask.setExcludeFromRecents(boolean)](https://developer.android.com/reference/android/app/ActivityManager.AppTask#setExcludeFromRecents(boolean))：API 21 起可用；设置或清除任务根 Intent 的 `FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS`。
- [ActivityManager.getAppTasks()](https://developer.android.com/reference/android/app/ActivityManager#getAppTasks())：返回调用应用所属任务。

项目 minSdk 30，Manifest 只有一个 Launcher `MainActivity`，没有自定义任务栈或永久 excludeFromRecents 标记，因此可以使用此 API；无需新增权限。

## 行为

“我的”页增加独立开关。切换时处理应用全部已有任务，包括已排除的任务；通过 SharedPreferences 同步保存，平台调用/保存失败会尝试恢复旧设置并提示失败。界面等待原生状态刷新后更新开关。

MainActivity 在 onCreate 和 onResume 应用已保存策略，覆盖新建任务、重新启动和回到原任务。没有修改 Launcher、Manifest、自动记账服务、渠道设置或账本结构。

## 验证与边界

Android 17 模拟器：设置 UI 开/关、现有任务标志、Activity 重建、Launcher 再启动、多文档任务继承和全部任务恢复，自动记账渠道配置保持不变。另在进程 force-stop 后用 MAIN/LAUNCHER 冷启动，确认保存的隐藏状态继续应用。

实测系统最近任务：开启后返回桌面，再打开最近任务，My wallet 卡片被排除；关闭后恢复。Android Launcher 从当前前台应用直接进入 Overview 时，可能仍展示当前任务的过渡卡片，即使系统任务信息已经是 isExcluded=true；返回桌面后重新查看会排除。此行为由系统 Launcher 决定，不能把任务标志验证等同于所有厂商所有进入路径的卡片立即消失。为保持正常使用，不强制关闭或移除当前任务。

额外尝试的两项微信/支付宝自动识别端到端回归，因模拟器缺少 `com.tencent.mm` / `com.eg.android.AlipayGphone` 测试夹具 Activity 而未完成（ActivityNotFoundException）；不能据此声称真实自动记账端到端验证通过。

浏览器回归覆盖 320/360/390/430 屏宽、150% 字号、开关等待确认与桥接失败。未在真实手机或厂商 Launcher 上验证；自动记账权限、前台运行限制仍由系统管理，此设置不作为保活措施。

验证命令：`node scripts/check-daily-ledger.cjs`、`node scripts/check-recents-setting.cjs`；Gradle `:core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest`；设备执行 `RecentTaskVisibilityTest`。
