package net.ankio.ledger.core

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs

/** Adapted from SmartLedger and Seamless Bookkeeping; provenance and MIT notices: third_party/bank-recognition. */
object BankMessages {
    data class Bank(val id:String,val name:String,val aliases:Set<String>,val senders:Set<String>,val packages:Set<String>,val accountKind:String="bank")
    val banks = listOf(
        Bank("icbc","工商银行",setOf("工商银行","工行","工银"),setOf("95588"),setOf("com.icbc","com.icbc.im","com.icbc.icbcmb","com.icbc.android"),"bank_icbc"),
        Bank("abc","农业银行",setOf("农业银行","农行","农银"),setOf("95599"),setOf("com.android.bankabc","com.abchina.abcpocket"),"bank_abc"),
        Bank("boc","中国银行",setOf("中国银行","中行"),setOf("95566"),setOf("com.chinamworld.bocmbci","com.boc.bocsoft.bocmbs"),"bank_boc"),
        Bank("ccb","建设银行",setOf("建设银行","建行","建银"),setOf("95533"),setOf("com.chinamworld.main","com.ccb.start","com.ccb.main"),"bank_ccb"),
        Bank("bocom","交通银行",setOf("交通银行","交行"),setOf("95559"),setOf("com.bankcomm.Bankcomm","com.bankcomm","com.bocomm"),"bank_bocom"),
        Bank("psbc","邮政储蓄银行",setOf("邮政储蓄银行","邮储银行","邮储","邮政储蓄"),setOf("95580"),setOf("com.yitong.mbank.psbc","com.chinapost.pbs","com.psbc")),
        Bank("cmb","招商银行",setOf("招商银行","招行"),setOf("95555"),setOf("cmb.pb","cmb.b2c","com.cmbchina.ccd.pluto.cmbActivity")),
        Bank("citic","中信银行",setOf("中信银行","中信"),setOf("95558"),setOf("com.ecitic.bank.mobile","com.citicbank")),
        Bank("ceb","光大银行",setOf("光大银行","光大"),setOf("95595"),setOf("com.cebbank.mobile.cemb","com.cebbank")),
        Bank("cmbc","民生银行",setOf("民生银行","民生"),setOf("95568"),setOf("cn.com.cmbc.newmbank","com.cmbc")),
        Bank("spdb","浦发银行",setOf("浦发银行","浦发"),setOf("95528"),setOf("cn.com.spdb.mobilebank.per","com.spdb.mobilebank")),
        Bank("pingan","平安银行",setOf("平安银行","平安口袋银行"),setOf("95511"),setOf("com.pingan.paces.ccms")),
        Bank("cgb","广发银行",setOf("广发银行","广发"),setOf("95508"),setOf("com.cgbchina.xpt","com.csii.gdmap")),
        Bank("cib","兴业银行",setOf("兴业银行","兴业"),setOf("95561"),setOf("com.cib.cibmb","com.cib")),
        Bank("hxb","华夏银行",setOf("华夏银行","华夏"),setOf("95577"),setOf("com.rytong.bankhx","com.hxb.mobile.client")),
    )
    data class Result(val bank:Bank,val tail:String?,val bill:ParsedBill,val wallet:String?)
    private val ignored=Regex("验证码|校验码|动态口令|交易失败|支付失败|扣款失败|交易未成功|未扣款|未支付|还款提醒|账单提醒|本期账单|账单已出|本月累计|累计消费|交易汇总|还款日|应还款|最低还款|待还款|额度提升|申请贷款|优惠券|满减|将于|即将|待支付|待扣款|预计到账|预约成功")
    private const val number="(?:[0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)(?:\\.[0-9]{1,2})?"
    private val actionMoney=Regex("(消费|支出|扣款|扣费|支付|转出|汇出|取款|提现|还款|收入|存入|转入|汇入|到账|入账|代发|退款|退回|返现)(?:人民币|RMB|CNY|金额|[ :：¥])*($number)\\s*元(?![0-9.])")
    private val bankLedgerMoney=Regex("(支出|收入|消费)\\([^()\\n]{1,60}\\)\\s*(?:人民币|RMB|CNY|¥)?\\s*($number)\\s*元")
    private val money=Regex("(?:人民币|RMB|CNY|¥)\\s*($number)(?![A-Za-z0-9.,])|(?<![A-Za-z0-9.,+\\-])($number)\\s*元")
    private val tailPatterns=listOf(
        Regex("(?:尾号|尾数|末四位|后四位)\\s*[:：为是]?\\s*([0-9]{4})(?![0-9])"),
        Regex("(?:卡号|账号|账户|储蓄卡|借记卡|信用卡|银行卡)\\s*[:：]?\\s*[(*xX•]*([0-9]{4})[)）]?(?![0-9])"),
        Regex("您(?:的)?\\s*([0-9]{4})\\s*(?:账户|账号|卡)")
    )
    private val income=setOf("收入","存入","转入","汇入","到账","入账","代发","退款","退回","返现")
    private val directionWords=Regex("消费|支出|扣款|扣费|转出|汇出|取款|提现|还款|收入|存入|转入|汇入|到账|入账|代发|退款|退回|返现")

    fun senderBank(sender:String):Bank? {
        val normalized=sender.trim().removePrefix("+86").removePrefix("0086")
        return banks.singleOrNull { normalized in it.senders }
    }
    fun packageBank(pkg:String):Bank?=banks.singleOrNull { pkg in it.packages }
    fun bank(capture:Capture):Bank?=when(capture.source) {
        Source.SMS->senderBank(capture.origin)
        Source.NOTIFICATION->packageBank(capture.origin)
        else->null
    }
    fun tails(text:String):Set<String> = tailPatterns.flatMap { it.findAll(normalize(text)).map { m->m.groupValues[1] }.toList() }.toSet()
    fun wallet(text:String):String? {
        val wechat=Regex("微信|财付通|财付通支付").containsMatchIn(text)
        val alipay=text.contains("支付宝") || text.contains("支付宝支付")
        return when { wechat && !alipay->"wechat";alipay && !wechat->"alipay";else->null }
    }

    fun parse(capture:Capture):Result? {
        val bank=bank(capture)?:return null
        if(capture.text.length !in 1..8192)return null
        val text=normalize(capture.text).replace(Regex("[\\t\\r ]+")," ")
        if(ignored.containsMatchIn(text))return null
        // The sender/package identifies the bank; a conflicting full bank name is not evidence of a transaction.
        if(banks.any { it.id!=bank.id && text.contains(it.name) } && !bank.aliases.any(text::contains))return null
        val hits=(actionMoney.findAll(text)+bankLedgerMoney.findAll(text)).map {
            (if(it.groupValues[1] in income)Direction.INCOME else Direction.EXPENSE) to Money.parseCents(it.groupValues[2])
        }.filter { it.second!=null && it.second!!>0 }.distinct().toList()
        if(hits.isEmpty() && !directionWords.containsMatchIn(text))return null
        val amounts=if(hits.isNotEmpty())hits.mapNotNull { it.second }.distinct() else {
            val withoutBalance=text.replace(Regex("(?:可用余额|账户余额|余额|可用额度|剩余额度)[^，。;；\\n]{0,48}"),"")
            money.findAll(withoutBalance).mapNotNull { m->Money.parseCents(m.groupValues[1].ifEmpty { m.groupValues[2] }) }.filter { it>0 }.distinct().toList()
        }
        if(amounts.isEmpty())return null
        val directions=if(hits.isNotEmpty())hits.map { it.first }.distinct() else directionWords.findAll(text)
            .map { if(it.value in income)Direction.INCOME else Direction.EXPENSE }.distinct().toList()
        val tailSet=tails(text)
        val at=transactionTime(text,capture.receivedAt)
        val refund=Regex("退款|退回|返现").containsMatchIn(text)
        val transfer=Regex("转入|转出|汇入|汇出|取款|提现|还款|充值|理财|基金|申购|赎回").containsMatchIn(text)
        val reason=when {
            amounts.size!=1->"短信或通知包含多笔金额，请核对交易金额"
            directions.size!=1->"收支方向不明确，请核对"
            tailSet.size!=1->"未提供唯一银行卡尾号，请选择账户"
            refund->"退款到账提醒，请核对是否已在原账单处理"
            transfer->"转账、还款或资金划转，请核对是否属于本人账户互转"
            hits.isEmpty()->"交易金额格式待核对"
            else->"已识别银行交易"
        }
        val merchant=Regex("(?:商户[：:]|在)([^，。;；\\n]{2,40}?)(?:消费|支付|[，。;；]|$)").find(text)?.groupValues?.get(1)?.trim()
            ?.takeIf { !it.contains("人民币") && !it.contains("尾号") } ?: bank.name
        val id=Regex("(?:交易流水号|交易单号|交易编号|流水号)[：: ]+([A-Za-z0-9_-]{6,80})(?![A-Za-z0-9_-])").find(text)?.groupValues?.get(1)
        val category=when { text.contains("工资") || text.contains("代发")->"工资";directions.singleOrNull()==Direction.INCOME->"其他收入";else->"其他" }
        return Result(bank,tailSet.singleOrNull(),ParsedBill(amounts.singleOrNull(),directions.singleOrNull(),merchant,category,
            at?:capture.receivedAt,id,reason=="已识别银行交易",reason,timeExplicit=at!=null),wallet(text))
    }

    private fun transactionTime(text:String,receivedAt:Long):Long? {
        val match=Regex("(?:(20[0-9]{2})[年/-])?([0-9]{1,2})[月/-]([0-9]{1,2})日?\\s*([0-9]{1,2}):([0-9]{2})(?::([0-9]{2}))?").find(text)?:return null
        val zone=ZoneId.systemDefault()
        val now=java.time.Instant.ofEpochMilli(receivedAt).atZone(zone)
        val year=match.groupValues[1].toIntOrNull()
        return (if(year!=null)listOf(year) else listOf(now.year-1,now.year,now.year+1)).mapNotNull { y->
            runCatching { LocalDateTime.of(y,match.groupValues[2].toInt(),match.groupValues[3].toInt(),match.groupValues[4].toInt(),
                match.groupValues[5].toInt(),match.groupValues[6].toIntOrNull()?:0).atZone(zone).toInstant().toEpochMilli() }.getOrNull()
        }.minByOrNull { abs(it-receivedAt) }?.takeIf { it<=receivedAt+60_000 && abs(it-receivedAt)<=7*86_400_000L }
    }
}
