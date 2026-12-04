# 银行通知及短信识别参考来源

本功能改编两个 MIT 项目的银行格式规则及接收流程，不把完整应用作为运行依赖。

| 项目 | 固定版本 | 参考文件 | 本地许可 |
| --- | --- | --- | --- |
| https://github.com/huanghhcri/SmartLedger | `8fb295328017d74811d1745d7c6f5ed858b52523` | `PaymentNotificationListener.kt`、`NotificationParser.kt`、`DedupHelper.kt` | `SmartLedger-MIT.txt` |
| https://github.com/DykiSensei/seamless-bookkeeping | `af717f9faa5658b2e67dcc61e200867951806734` | `SmsParser.kt`、`SmsBroadcastReceiver.kt` | `SeamlessBookkeeping-MIT.txt` |

移植位置：`core/.../BankMessages.kt` 及 `app/.../capture/Bank*`。本地改动包括精确来源白名单、整数分金额、排除余额、合并分段短信、独立授权开关、银行与尾号账户匹配、持久化事件指纹，以及保守的跨渠道重复候选处理。

银行名单代表规则入口，不代表所有版本均经过实机验证。当前测试使用合成文案；应使用脱敏真实样本继续校准。MIT 原文保留于本目录并随 APK 的许可清单分发。
