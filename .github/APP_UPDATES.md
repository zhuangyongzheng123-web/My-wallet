# 应用更新与公开分发

用户于 2026-12-04 同意将开发仓库设为公开，并将源码、Git 历史、问题反馈与正式发布集中到 `zhuangyongzheng123-web/My-wallet`。Release 继续提供 APK 对应的源码 ZIP。

## 使用方式

「我的 → 应用更新」显示当前版本，支持检查、查看说明、下载进度和安装更新。启动时检查默认开启，成功检查后 24 小时内不重复自动检查；失败后至多每小时自动重试一次。自动检查只提示，由用户决定下载与安装。开关保存在本机。

下载和检查在应用协程中运行，切换页面或移除最近任务不会主动取消；系统终止进程时未完成的下载仍会中断，下次需要重新检查和下载。已完成下载的版本信息持久保存，进程重启时重新校验文件并恢复安装入口，兼容系统在改变安装授权后终止应用进程的行为。没有下载前台服务或后台保活承诺。

首次安装更新时，Android 可能要求允许 My wallet 安装未知应用。返回应用后点击「继续安装」，再由系统确认安装。签名与当前应用一致、版本号递增，沿正常覆盖升级路径保留应用数据。用户取消安装不会删除账本。

1.0.0 没有更新入口，需要手动安装一次 1.0.1，之后才能使用应用内更新。

## 更新源

1.0.4 起的更新仓库：`zhuangyongzheng123-web/My-wallet`。正式版从 `/releases/latest/download/latest.json` 获取清单；APK 使用明确的版本下载路径。清单和 APK 均依次尝试 `gh-proxy.com`、`ghfast.top`、GitHub 直连。本机直连检查时前者可用、后者连接超时，因此优先使用本机实测可用的入口。

这些公共加速服务不由本项目运营，不能保证中国大陆所有网络均可访问。后续更换源时需修改 `AppUpdateSpec.sources`；版本清单的 APK 地址仍限定到本项目公开仓库。第三方下载端会看到必要的网络请求信息，不接收账本或截图。APK 不携带 GitHub Token。

清单限制包名、ABI、版本格式、大小、SHA-256 和固定发布路径。安装前检查文件大小、SHA-256、APK 实际包名和版本、Android 最低版本，以及与已安装应用完全一致的当前签名证书；镜像提供的哈希不能代替签名验证。不支持密钥轮换或版本降级。

## 发布

先提交源码并构建、签名 Release APK，再导出该提交的对应源码：

```powershell
python scripts/check-public-source.py --output output/releases/v1.0.4/My-wallet-1.0.4-source.zip
python scripts/publish-app-update.py --apk output/releases/v1.0.4/My-wallet-1.0.4-arm64-v8a.apk --source output/releases/v1.0.4/My-wallet-1.0.4-source.zip --notes output/releases/v1.0.4/notes.md --source-commit <完整提交哈希> --dry-run
```

确认产物后去掉 `--dry-run`，脚本使用现有 `gh` 登录发布到公开分发仓库。需要预装 Android SDK、JDK，设置 `ANDROID_HOME`、`JAVA_HOME`。首次创建公开仓库时应先写入 README，便于生成版本标签。

脚本核对 APK 签名、非调试状态、ARM64 架构和源码清单，再生成 `latest.json` 与校验文件；创建完整 Release 草稿，核对远端每个附件的 SHA-256 后才发布为 Latest。已存在的同版本 Release 不覆盖。脚本只发布，不构建、不保管密钥，也不修改源码仓库的分支。

每次必须提高 `app/build.gradle.kts` 的 `versionCode`，并使源码与 APK 版本一致；保留已有发布文件，以免下载中的用户失败。发布后需检查匿名读取清单、下载和覆盖安装；本机代理环境的成功不能视为所有大陆网络的实测。

## 1.0.4 仓库迁移

1.0.1–1.0.3 固定访问旧 `My-wallet-releases`，并严格拒绝其他仓库的 APK 路径。因此旧仓库保留 1.0.4 过渡发布，APK 和源码 ZIP 与主仓库的 1.0.4 完全相同，但 `latest.json` 中的 APK URL 仍指向旧仓库。升级后的 1.0.4 从主仓库检查后续更新，不放宽签名或下载地址校验。

使用同一组已签名产物，在正常发布命令后加 `--legacy-bridge --dry-run` 核对旧入口清单，再去掉 `--dry-run` 发布过渡包。旧入口专用清单和校验文件输出到当前版本目录的 `legacy-update/`，不覆盖主入口文件。脚本只允许 1.0.4 / 125 使用此参数。

保留旧仓库、历史发布和过渡包，避免尚未打开应用的用户失去更新路径。旧仓库 README 指向新的正式发布页；未来版本只发主仓库。1.0.3 原始发布附件也复制到主仓库，原有文件与校验值保持不变。
