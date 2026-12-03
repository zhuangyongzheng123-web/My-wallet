package net.ankio.ledger.core

import java.time.LocalDateTime

/** Evidence shared by the recipient result gate and later bill-detail enrichment. */
object WechatIncomingTransfer {
    private fun compact(text:String)=normalize(text).filterNot(Char::isWhitespace)
    private val senderHeader=Regex("^转账\\s*[-—－]\\s*来自\\s*(.{1,80})$")
    private val date="(20[0-9]{2})[年/.-]([0-9]{1,2})[月/.-]([0-9]{1,2})日?([0-9]{1,2})[:：]([0-9]{2})(?:[:：]([0-9]{2}))?"
    fun recipientResult(text:String):Boolean=compact(text).contains("你已收款,资金已存入零钱") ||
        compact(text).contains("你已收款，资金已存入零钱")
    fun sender(text:String):String?=text.lineSequence().map { normalize(it).trim() }
        .mapNotNull { senderHeader.matchEntire(it)?.groupValues?.get(1)?.trim() }.filter(String::isNotBlank).distinct().singleOrNull()
    fun completed(text:String):Boolean=recipientResult(text) ||
        sender(text)!=null && compact(text).contains("已存入零钱")

    /** Both timestamps, amount and completed recipient evidence are required; no invented order ID. */
    fun identity(text:String,amountCents:Long):String? {
        if(amountCents<=0 || !completed(text))return null
        val input=compact(text)
        fun time(label:String):LocalDateTime?=Regex("$label[:：]?$date").findAll(input).mapNotNull { match ->
            runCatching { val g=match.groupValues
                LocalDateTime.of(g[1].toInt(),g[2].toInt(),g[3].toInt(),g[4].toInt(),g[5].toInt(),g[6].toIntOrNull()?:0)
            }.getOrNull()
        }.distinct().toList().singleOrNull()
        val sent=time("转账时间")?:return null
        val received=time("收款时间")?:return null
        if(received<sent)return null
        return "wechat-incoming|$amountCents|$sent|$received"
    }
}
