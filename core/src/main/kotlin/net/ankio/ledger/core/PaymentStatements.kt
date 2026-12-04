package net.ankio.ledger.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale

/** Official exports are evidence, not instructions: only known fields and states affect money. */
object PaymentStatements {
    data class Issue(val row:Int,val message:String)
    data class Entry(val row:Int,val order:String,val bill:ParsedBill,val note:String,val review:Boolean=false)
    data class Document(val provider:String,val entries:List<Entry>,val skipped:List<Issue>,val errors:List<Issue>,val total:Int)
    private val wechat=listOf("交易时间","交易类型","交易对方","商品","收/支","金额(元)","支付方式","当前状态","交易单号","商户单号","备注")
    private val alipay=listOf("交易时间","交易分类","交易对方","对方账号","商品说明","收/支","金额","收/付款方式","交易状态","交易订单号","商家订单号","备注")
    private val dateFormat=DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss",Locale.ROOT).withResolverStyle(ResolverStyle.STRICT)
    private val orderPattern=Regex("[A-Za-z0-9][A-Za-z0-9_-]{3,159}")
    private val refundAmountPattern=Regex("已退款[（(]?\\s*[¥￥]?([0-9]+(?:\\.[0-9]{1,2})?)[)）]?")
    private data class Raw(val row:Int,val order:String,val merchantOrder:String,val at:Long,val kind:String,val merchant:String,
        val product:String,val direction:String,val amount:Long,val method:String,val status:String,val memo:String) {
        fun refundCredit(provider:String)=if(provider=="wechat")direction=="收入" && (kind.contains("退款") || status.contains("退款"))
            else kind=="退款" || status=="退款成功" && direction!="支出"
    }

    /** null means a UTF-8 legacy CSV; legacy schema validation remains the caller's responsibility. */
    fun read(bytes:ByteArray):Document? = try { readDocument(bytes) }
        catch(error:java.io.IOException) { throw IllegalArgumentException("账单文件不完整或编码无效，请使用原始导出文件",error) }

    private fun readDocument(bytes:ByteArray):Document? {
        require(bytes.size<=8*1024*1024) { "账单文件超过 8 MB，请分批导入" }
        val zip=bytes.size>=4 && bytes[0]==0x50.toByte() && bytes[1]==0x4b.toByte()
        var fallback=false
        val tables=if(zip)StatementTable.xlsx(bytes) else {
            val text=try { decode(bytes,Charsets.UTF_8) }
            catch(_:CharacterCodingException) { fallback=true;decode(bytes,Charset.forName("GB18030")) }
            listOf(StatementTable.Table(StatementTable.csv(text.removePrefix("\uFEFF"))))
        }
        val matches=tables.flatMap { table ->
            table.rows.take(200).mapIndexedNotNull { index,row ->
                val header=row.cells.map(String::trim).dropLastWhile(String::isEmpty)
                val provider=when { header.size==wechat.size && header.toSet()==wechat.toSet() -> "wechat"
                    header.size==alipay.size && header.toSet()==alipay.toSet() -> "alipay";else -> null }
                provider?.let { Triple(table,index,it) }
            }
        }
        require(matches.size<=1) { "文件包含多个账单表，请分别导入" }
        val match=matches.singleOrNull()
        if(match==null) {
            require(!zip && !fallback) { "未找到微信或支付宝官方账单表头，请选择原始导出文件" }
            return null
        }
        val (table,headerIndex,provider)=match
        require(!fallback || provider=="alipay") { "仅支付宝官方 CSV 支持 GBK/GB18030 编码" }
        val header=table.rows[headerIndex].cells.map(String::trim).dropLastWhile(String::isEmpty)
        val errors=mutableListOf<Issue>();val skipped=mutableListOf<Issue>();val raw=mutableListOf<Raw>()
        var total=0
        for(row in table.rows.drop(headerIndex+1)) {
            if(row.cells.all(String::isBlank))continue
            // Official exports can end with a separator and a human-readable summary.
            if(row.cells.first().trim().matches(Regex("[-—]{3,}.*")))break
            require(++total<=50_000) { "最多导入 50000 笔，请分批导入" }
            try {
                val cells=row.cells.map(String::trim).toMutableList()
                while(cells.size>header.size && cells.last().isEmpty())cells.removeAt(cells.lastIndex)
                while(cells.size<header.size)cells.add("")
                require(cells.size==header.size && cells.all { it.length<=1024 }) { "列数或字段长度无效" }
                require(cells.none { it in setOf("[不支持公式]","[不支持的单元格类型]") }) { "账单含公式或不支持的单元格，请使用原始导出文件" }
                val f=header.zip(cells).toMap()
                fun field(wx:String,ali:String=wx)=f.getValue(if(provider=="wechat")wx else ali)
                val order=field("交易单号","交易订单号")
                require(orderPattern.matches(order)) { "交易订单号缺失或格式无效，请使用原始文件" }
                val at=time(field("交易时间"),table.date1904)
                raw.add(Raw(row.number,order,field("商户单号","商家订单号").takeUnless { it in setOf("/","-") }.orEmpty(),at,
                    field("交易类型","交易分类"),field("交易对方").take(1024).ifBlank { "未命名商户" },
                    field("商品","商品说明"),field("收/支"),money(field("金额(元)","金额")),
                    field("支付方式","收/付款方式"),field("当前状态","交易状态"),field("备注")))
            } catch(error:IllegalArgumentException) { errors.add(Issue(row.number,error.message ?: "字段无效")) }
        }
        val conflicts=raw.groupBy { it.order }.values.filter { group -> group.distinct().map { it.copy(row=0) }.distinct().size>1 }.flatten().toSet()
        conflicts.forEach { errors.add(Issue(it.row,"同一订单在文件中有不同内容，请核对")) }
        raw.removeAll(conflicts)
        val entries=mutableListOf<Entry>()
        val originals=raw.filter { it.direction=="支出" && !it.refundCredit(provider) }
        val byMerchantOrder=originals.distinctBy { it.order }.groupBy { it.merchantOrder }
        val refunds=raw.filter { it.refundCredit(provider) }
        val linked=mutableMapOf<String,MutableList<Raw>>()
        // Merchant order alone can be reused. Require the full original platform order as well.
        for(refund in refunds) {
            val completed=if(provider=="alipay")refund.status=="退款成功" else refund.status=="已全额退款" || refundAmountPattern.matches(refund.status)
            if(!completed)continue
            val group=byMerchantOrder[refund.merchantOrder].orEmpty()
            // Reused merchant IDs are ambiguous; cap matching work and leave those refunds for review.
            val candidates=if(refund.merchantOrder.isEmpty() || group.size>64)emptyList() else group.filter { original ->
                refund.at>=original.at && refund.order!=original.order && refund.order.contains(original.order) }
            candidates.singleOrNull()?.let { linked.getOrPut(it.order) { mutableListOf() }.add(refund) }
        }
        val consumed=mutableSetOf<Raw>()
        for(row in raw.filterNot { it.refundCredit(provider) }) {
            val credits=linked[row.order].orEmpty()
            try {
                val entry=entry(provider,row,credits)
                if(entry==null)skipped.add(Issue(row.row,skipReason(provider,row)))
                else {
                    entries.add(entry)
                    if(!entry.review && entry.bill.refund!=null)credits.forEach { credit ->
                        if(consumed.add(credit))skipped.add(Issue(credit.row,"退款已并入第 ${row.row} 行原支出"))
                    }
                }
            } catch(error:IllegalArgumentException) { errors.add(Issue(row.row,error.message ?: "字段无效")) }
        }
        for(refund in refunds.filterNot { it in consumed }) {
            if(refund.amount==0L) { skipped.add(Issue(refund.row,"零金额记录不产生收支"));continue }
            val completed=refund.status=="退款成功" || provider=="wechat" &&
                (refund.status=="已全额退款" || refundAmountPattern.matches(refund.status))
            val reason=if(completed)"" else "退款状态“${refund.status.take(40)}”需要核对"
            entries.add(Entry(refund.row,refund.order,ParsedBill(if(completed)refund.amount else null,
                if(completed)Direction.INCOME else null,refund.merchant,if(completed)"退款" else "退款待核对",
                refund.at,refund.order,completed,reason,true),
                note(provider,refund,"退款金额：¥${Money.display(refund.amount)}；"+
                    if(completed)"独立退款按收入入账，未抵扣原支出" else reason),!completed))
        }
        return Document(provider,entries.sortedBy { it.row },skipped.sortedBy { it.row },errors,total)
    }

    private fun entry(provider:String,row:Raw,credits:List<Raw>):Entry? {
        if(row.amount==0L || isMovement(provider,row) || row.direction=="不计收支")return null
        var reason=""
        val direction=when(row.direction) { "支出" -> Direction.EXPENSE;"收入" -> Direction.INCOME;else -> null }
        if(direction==null)reason="收支方向不明确，请核对"
        var refunded=0L
        val creditTotal=credits.distinctBy { it.order }.fold(0L) { sum,credit -> Math.addExact(sum,credit.amount) }
        require(creditTotal<=row.amount) { "关联退款超过原付款金额，请核对" }
        if(direction==Direction.EXPENSE) {
            val explicit=when {
                row.status=="已全额退款" || row.status=="对方已退还" -> row.amount
                row.status.contains("已退款") -> refundAmountPattern.matchEntire(row.status)?.groupValues?.get(1)?.let(::money)
                else -> null
            }
            if(explicit!=null) {
                require(explicit<=row.amount && creditTotal<=explicit) { "退款金额与原交易状态冲突" };refunded=explicit
            } else refunded=creditTotal
            if(row.status.contains("退款") && explicit==null && credits.isEmpty())reason="原支出有退款标记，但缺少完整退款金额，请核对"
        }
        if(row.status in setOf("交易关闭","交易失败","还款失败","已关闭","已撤销")) {
            if(refunded==0L)return null
            if(refunded!=row.amount)reason="交易已关闭，但关联退款未覆盖原付款，请核对"
        } else if(row.status !in setOf("交易成功","支付成功","对方已收钱","已转账","已存入零钱","已到账","等待确认收货",
                "已全额退款","对方已退还") && !row.status.startsWith("已退款"))reason=reason.ifBlank { "交易状态“${row.status.take(40)}”需要核对" }
        val refund=if(refunded>0)RefundInfo(provider,row.amount,refunded) else null
        val review=reason.isNotEmpty()
        val evidence=if(refunded>0)"原付款：¥${Money.display(row.amount)}；退款：¥${Money.display(refunded)}；" else ""
        return Entry(row.row,row.order,ParsedBill(if(review && refunded>0)null else row.amount-refunded,direction,row.merchant,category(provider,row,direction),row.at,
            row.order,!review,reason,true,if(review)null else refund),note(provider,row,evidence+reason),review)
    }

    private fun isMovement(provider:String,row:Raw):Boolean {
        if(provider=="wechat")return row.kind in setOf("零钱充值","零钱提现","充值","提现","零钱通转入","零钱通转出")
        if(row.kind in setOf("信用借还","账户存取"))return true
        return row.kind=="投资理财" && Regex("转入|转出|买入|卖出|赎回|申购").containsMatchIn(row.product)
    }
    private fun skipReason(provider:String,row:Raw)=when {
        row.amount==0L -> "零金额记录不产生收支"
        isMovement(provider,row) -> "充值、提现、借还款或理财本金流动，不计收支"
        row.direction=="不计收支" -> "原账单标记不计收支"
        else -> "交易关闭、失败或撤销，未入账"
    }
    private fun category(provider:String,row:Raw,direction:Direction?):String {
        if(provider=="alipay")return row.kind.ifBlank { "其他" }
        return when { row.kind.contains("红包") -> "红包";direction==Direction.INCOME -> "其他收入";else -> "其他" }
    }
    private fun note(provider:String,row:Raw,reason:String)=buildList {
        add(if(provider=="wechat")"微信账单导入" else "支付宝账单导入")
        if(reason.isNotBlank())add(reason)
        if(row.product !in setOf("","/","-"))add("商品：${row.product}")
        if(row.method.isNotBlank())add("方式：${row.method}")
        add("状态：${row.status}")
        if(row.memo !in setOf("","/","-"))add(row.memo)
    }.joinToString("；").take(500)

    private fun decode(bytes:ByteArray,charset:Charset)=charset.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
    private fun money(raw:String):Long {
        val value=raw.removePrefix("¥").removePrefix("￥").trim()
        require(value.matches(Regex("[0-9]+(?:\\.[0-9]{1,2})?"))) { "金额须为非负数字，最多两位小数" }
        val cents=try { BigDecimal(value).movePointRight(2).longValueExact() } catch(_:ArithmeticException) { throw IllegalArgumentException("金额过大") }
        require(cents in 0..Money.MAX_CENTS) { "金额超出支持范围" };return cents
    }
    private fun time(value:String,date1904:Boolean):Long {
        val local=try {
            if(value.matches(Regex("[0-9]{1,6}(?:\\.[0-9]+)?"))) {
                val seconds=BigDecimal(value).multiply(BigDecimal(86400)).setScale(0,RoundingMode.HALF_UP).longValueExact()
                (if(date1904)LocalDate.of(1904,1,1) else LocalDate.of(1899,12,30)).atStartOfDay().plusSeconds(seconds)
            } else LocalDateTime.parse(value,dateFormat)
        } catch(_:Exception) { throw IllegalArgumentException("交易时间无效") }
        val millis=local.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        require(millis in 1..4_102_444_800_000L) { "交易时间超出支持范围" };return millis
    }
}
