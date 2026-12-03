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

## 当前前台任务的补充处理（2026-12-04）

只设置 exclude 标志不够：Launcher 可以在 Overview 中额外展示当前运行任务，Activity 甚至保持 RESUMED。因此不把 onPause/onStop 或失去焦点当作进入最近任务的可靠依据。

Activity 动态监听系统 ACTION_CLOSE_SYSTEM_DIALOGS，且只在 reason=recentapps、界面仍可用、没有外部 Activity 往返、隐藏开关开启时执行：先取得 WebView 当前页面和草稿，连同待处理设置状态同步保存，再通过所属 Activity.finishAndRemoveTask 移除当前界面任务。重复事件只处理一次。通知栏、系统对话框和普通 Home 事件不触发移除；正常返回桌面依靠 exclude 标志隐藏。图片/文档选择及设置跳转期间保留调用任务。

下一次桌面启动恢复页面和手动记账草稿。桌面入口保持启用；进程和自动识别服务不主动停止。已启动的导入、备份、导出使用应用作用域，避免界面任务移除取消文件工作。

**交互代价：**移除正在参与 Overview 动画的任务，可能让系统回到桌面；此时需要再次上滑停留来查看其他应用。实测简单移到后台仍会保留当前卡片，延迟移除也未稳定消除这个动画影响。本实现优先保证任务实际移除，不能声称手势动画与关闭开关时完全一样。

**兼容范围：**recentapps 是系统实现使用的 reason 字符串，不是 Android 对各厂商桌面保证的公开常量。Android 17 模拟器已验证收到该事件；用户提供的是 Xiaomi MIX Flip、Android 16、系统 3.0.306.0.WNICNXM.C11、底部手势，目前没有该真机连接，不能将模拟器结果视为小米适配已经通过。

## 验证与边界

Android 17 手势导航模拟器：真实底部上滑停留后任务被移除；Launcher 再次启动恢复金额、商户、备注和手动记账面板；关闭开关后进入最近任务保留任务。另覆盖通知栏、图片选择器与最近任务往返、多文档任务、Activity 重建及状态持久化。

自动识别回归检查绑定真实无障碍服务并开启自动渠道；移除 UI 任务后确认同一个服务实例仍连接、CaptureRuntime 仍运行、渠道配置保持不变；已开始的文件工作可以继续完成。这不代替真实微信/支付宝支付端到端测试。模拟器缺少两者的测试夹具 Activity，相关端到端验证仍未完成。

浏览器回归覆盖 320/360/390/430 屏宽、150% 字号、开关等待确认与桥接失败。隐藏最近任务不作为保活措施。

验证命令：`node scripts/check-recents-setting.cjs`；Gradle `:core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleDebugAndroidTest`；设备执行 `RecentTaskVisibilityTest`、`ExportSaveTest`、`CsvImportFlowTest`。

本次回归结果：core 121 项、app 单元测试 16 项通过；lint 0 errors / 80 warnings。设备侧设置相关 5 项、CSV 导入流程与实际 CSV/ZIP 导出通过。导出测试原先在原生“完成”消息后立即读取弹窗关闭状态，现改为等待异步关闭事件，避免测试读到两个 WebView 事件之间的瞬间。
