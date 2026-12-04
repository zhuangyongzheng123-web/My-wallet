package net.ankio.ledger.ui

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.widget.CheckBox
import android.widget.LinearLayout
import net.ankio.ledger.capture.BankNotificationService
import net.ankio.ledger.core.BankMessages
import net.ankio.ledger.core.Source
import net.ankio.ledger.ledger

internal class BankCaptureController(private val activity:MainActivity) {
    private val app get()=activity.ledger
    fun change(key:String,enabled:Boolean) {
        val source=source(key)?:return
        if(!enabled) { app.bankCapture.setEnabled(source,false);app.changed();activity.refresh();return }
        val sms=source==Source.SMS
        val sheet=MintDialog(activity,if(sms)"开启银行消费短信识别" else "开启银行 App 通知识别")
        sheet.content.addView(sheet.text(if(sms)
            "仅接收开启后新到达、来自已选银行服务号码的交易短信，不读取历史短信。验证码、营销、失败交易和还款提醒不记账。短信内容只在本机处理。"
            else "系统授权允许 My wallet 访问通知；应用只处理已选银行 App 的交易通知，不采集聊天等其他应用通知。通知内容只在本机处理，没有交易金额的提醒无法识别。",14,MintDialog.INK))
        sheet.content.addView(sheet.text("按银行名称及四位卡尾号匹配账户。请在账户名称或说明中填写尾号，例如“招商银行 1234”。未匹配账户、疑似重复、退款和资金划转会进入首页待确认，确认前不计入收支。",14,MintDialog.MUTED).apply { setPadding(0,sheet.dp(12),0,0) })
        sheet.action(if(app.bankCapture.permitted(source))"同意并开启" else "同意并前往授权",true) {
            sheet.dismiss();app.bankCapture.setEnabled(source,true);app.changed();activity.refresh()
            if(!app.bankCapture.permitted(source))authorize(source) else if(!sms)rebind()
        }
        sheet.action("取消") { sheet.dismiss() };sheet.show()
    }
    fun configure() {
        val sheet=MintDialog(activity,"银行交易识别","只处理勾选银行的新通知和短信")
        sheet.content.addView(sheet.text("首次默认选择六大行及招商银行。不同银行与手机的提醒格式可能不同，未识别的交易可用截图或手动补录。",14,MintDialog.MUTED))
        val selected=app.bankCapture.selected()
        BankMessages.banks.forEach { bank->
            sheet.content.addView(CheckBox(activity).apply {
                text=bank.name;textSize=16f;setTextColor(MintDialog.INK);minHeight=sheet.dp(48)
                buttonTintList=android.content.res.ColorStateList.valueOf(MintDialog.GREEN)
                isChecked=bank.id in selected
                setOnCheckedChangeListener { _,checked->app.bankCapture.select(bank.id,checked);app.changed();activity.refresh() }
            },LinearLayout.LayoutParams(-1,-2))
        }
        sheet.label("系统授权")
        sheet.action("检查银行 App 通知授权") { sheet.dismiss();authorize(Source.NOTIFICATION) }
        sheet.action("检查银行消费短信授权") { sheet.dismiss();authorize(Source.SMS) }
        sheet.content.addView(sheet.text("关闭开关即停止采集；系统通知使用权可在系统设置中撤销。银行识别开关与账本备份分别保存，恢复备份不会开启监听。",13,MintDialog.MUTED).apply { setPadding(0,sheet.dp(12),0,0) })
        sheet.show()
    }
    private fun authorize(source:Source) {
        try {
            if(source==Source.SMS) {
                if(app.bankCapture.permitted(source))activity.message("短信接收权限已授权；请通过对应开关开启识别")
                else activity.requestPermissions(arrayOf(Manifest.permission.RECEIVE_SMS),SMS_PERMISSION)
            } else {
                val detail=Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                    Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,ComponentName(activity,BankNotificationService::class.java).flattenToString())
                try { activity.startActivity(detail) } catch(_:Exception) { activity.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            }
        } catch(_:Exception) { activity.message("无法打开授权，请到系统应用设置中检查权限") }
    }
    fun permissionResult() {
        if(!app.bankCapture.permitted(Source.SMS)) {
            app.bankCapture.setEnabled(Source.SMS,false)
            activity.message("未获得短信接收权限，短信识别已关闭；可在系统应用权限中检查")
        }
        app.changed();activity.refresh()
    }
    fun resume() { if(app.bankCapture.enabled(Source.NOTIFICATION) && app.bankCapture.permitted(Source.NOTIFICATION) && !BankNotificationService.connected)rebind() }
    private fun rebind() { runCatching { NotificationListenerService.requestRebind(ComponentName(activity,BankNotificationService::class.java)) } }
    private fun source(key:String)=when(key) { "sms"->Source.SMS;"notification"->Source.NOTIFICATION;else->null }
    companion object { const val SMS_PERMISSION=18 }
}
