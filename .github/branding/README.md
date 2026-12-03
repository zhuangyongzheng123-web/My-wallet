# My wallet 应用图标

2026-12-03 随项目更名重新设计：钱包轮廓承载字母 M，以深绿、浅绿配合当前「日常收支」界面。

- my-wallet-icon.svg：108 × 108 坐标的矢量母版，含完整背景。
- my-wallet-icon.png：1024 × 1024 展示图，用于 README 等场景。
- my-wallet-foreground.svg / my-wallet-foreground.png：透明前景及 1024 × 1024 导出。
- 背景色 #173E31，钱包色 #E5F0DC，搭扣色 #B7D69A。
- Android 自适应图标：mipmap-anydpi/ic_launcher.xml，背景引用 my_wallet_green，前景引用 drawable/my_wallet_launcher_foreground.xml。
- 系统主题单色图标：drawable/my_wallet_monochrome.xml，由 ic_ledger.xml 引用。
- 通知小图标：drawable/my_wallet_notification_small.xml；通知大图标：drawable/my_wallet_notification_icon.xml。

本轮直接绘制 SVG 与 Android VectorDrawable，PNG 由矢量渲染导出，没有引入第三方图标素材或新增运行依赖。已检查圆形裁切、圆角方形和 48px 展示；设备实际效果待后续安装验证。

## 上游素材归档

upstream/huayoupu-icon.png、upstream/huayoupu-prompt.txt 和 upstream/android/ 保留原花有谱「账页开花」图标及适配版本，仅供溯源，不再作为应用启动资源。原素材生成方法和许可见 NOTICE.md，原提示词保持原文。

桌面显示名称为 My wallet；包名、备份结构与识别服务组件保持兼容。
