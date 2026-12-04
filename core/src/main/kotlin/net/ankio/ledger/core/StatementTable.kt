package net.ankio.ledger.core

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.ext.DefaultHandler2
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory

/** Bounded, read-only table decoding. Workbook formulas and external resources are never used. */
object StatementTable {
    const val MAX_ROWS = 50_200
    data class Row(val number:Int, val cells:List<String>)
    data class Table(val rows:List<Row>, val date1904:Boolean=false)

    fun csv(text:String):List<Row> {
        val rows=mutableListOf<Row>()
        var row=mutableListOf<String>()
        val cell=StringBuilder()
        var quoted=false;var closed=false;var i=0;var line=1;var startLine=1
        fun addCell() { require(row.size<64) { "CSV 列数过多" };row.add(cell.toString());cell.setLength(0);closed=false }
        fun addRow() {
            addCell()
            if(row.any { it.isNotEmpty() })rows.add(Row(startLine,row))
            row=mutableListOf();require(rows.size<=MAX_ROWS) { "最多导入 50000 笔，请分批导入" }
        }
        while(i<text.length) {
            val c=text[i++]
            if(quoted) {
                if(c=='"') { if(i<text.length && text[i]=='"') { cell.append('"');i++ } else { quoted=false;closed=true } }
                else { require(c!='\u0000') { "CSV 字段格式错误" };cell.append(c) }
            } else when(c) {
                '"' -> { require(cell.isEmpty() && !closed) { "CSV 引号格式错误" };quoted=true }
                ',' -> addCell()
                '\r' -> { require(i<text.length && text[i++]=='\n') { "CSV 换行格式错误" };addRow();line++;startLine=line }
                '\n' -> { addRow();line++;startLine=line }
                else -> { require(!closed && c!='\u0000') { "CSV 字段格式错误" };cell.append(c) }
            }
            if(quoted && c=='\n')line++
            require(cell.length<=32_768) { "CSV 单元格过长" }
        }
        require(!quoted) { "CSV 引号未闭合，文件可能不完整" }
        if(cell.isNotEmpty() || row.isNotEmpty() || closed)addRow()
        return rows
    }

    fun xlsx(bytes:ByteArray):List<Table> {
        val parts=mutableMapOf<String,ByteArray>()
        var total=0;var count=0
        ZipInputStream(bytes.inputStream()).use { zip ->
            while(true) {
                val entry=zip.nextEntry ?: break
                require(++count<=512) { "XLSX 文件结构过大" }
                val keep=entry.name in setOf("xl/workbook.xml","xl/_rels/workbook.xml.rels","xl/sharedStrings.xml") ||
                    entry.name.matches(Regex("xl/worksheets/[^/]+\\.xml"))
                val output=if(keep)ByteArrayOutputStream() else null
                val buffer=ByteArray(8192)
                var size=0
                while(true) {
                    val n=zip.read(buffer);if(n<0)break
                    size+=n;total+=n
                    require(size<=16*1024*1024 && total<=32*1024*1024) { "XLSX 解压内容过大，请分批导出" }
                    output?.write(buffer,0,n)
                }
                if(output!=null)require(parts.put(entry.name,output.toByteArray())==null) { "XLSX 存在重复部件" }
                zip.closeEntry()
            }
        }
        require("xl/workbook.xml" in parts && "xl/_rels/workbook.xml.rels" in parts) { "请选择微信支付导出的 XLSX 文件" }
        var date1904=false
        val sheetIds=mutableListOf<String>()
        xml(parts.getValue("xl/workbook.xml"),object:DefaultHandler2() {
            override fun startElement(uri:String,local:String,qName:String,a:Attributes) {
                if(local=="workbookPr")date1904=a.getValue("date1904") in setOf("1","true")
                if(local=="sheet")sheetIds.add(a.getValue("http://schemas.openxmlformats.org/officeDocument/2006/relationships","id") ?: "")
            }
        })
        require(sheetIds.size in 1..8) { "XLSX 工作表数量不支持" }
        val targets=mutableMapOf<String,String>()
        xml(parts.getValue("xl/_rels/workbook.xml.rels"),object:DefaultHandler2() {
            override fun startElement(uri:String,local:String,qName:String,a:Attributes) {
                if(local=="Relationship" && a.getValue("TargetMode")!="External") {
                    val raw=a.getValue("Target") ?: return
                    val target=if(raw.startsWith('/'))raw.drop(1) else "xl/$raw"
                    if(target.matches(Regex("xl/worksheets/[^/.][^/]*\\.xml")))targets[a.getValue("Id")]=target
                }
            }
        })
        val strings=mutableListOf<String>()
        var chars=0
        parts["xl/sharedStrings.xml"]?.let { data ->
            xml(data,object:DefaultHandler2() {
                var inText=false;var phonetic=false;val value=StringBuilder()
                override fun startElement(uri:String,local:String,qName:String,a:Attributes) {
                    when(local) { "si" -> value.setLength(0);"rPh" -> phonetic=true;"t" -> inText=!phonetic }
                }
                override fun characters(ch:CharArray,start:Int,length:Int) {
                    if(inText) { value.append(ch,start,length);require(value.length<=32_768 && chars+value.length<=8*1024*1024) { "XLSX 文本过大" } }
                }
                override fun endElement(uri:String,local:String,qName:String) {
                    when(local) {
                        "t" -> inText=false
                        "rPh" -> phonetic=false
                        "si" -> { chars+=value.length;require(strings.size<400_000) { "XLSX 文本过多" };strings.add(value.toString()) }
                    }
                }
            })
        }
        var rowCount=0;var cellChars=0
        return sheetIds.map { id ->
            val target=targets[id] ?: throw IllegalArgumentException("XLSX 工作表引用无效")
            val data=parts[target] ?: throw IllegalArgumentException("XLSX 工作表缺失")
            val rows=mutableListOf<Row>()
            xml(data,object:DefaultHandler2() {
                var number=0;var col=0;var kind="";var reading=false;var formula=false;var phonetic=false
                var cells=mutableListOf<String>();val value=StringBuilder()
                override fun startElement(uri:String,local:String,qName:String,a:Attributes) {
                    when(local) {
                        "row" -> {
                            number=a.getValue("r")?.toIntOrNull() ?: (number+1)
                            require(number in 1..1_048_576 && ++rowCount<=MAX_ROWS) { "XLSX 行数过多" };cells=mutableListOf()
                        }
                        "c" -> {
                            val address=a.getValue("r") ?: throw IllegalArgumentException("XLSX 单元格地址缺失")
                            require(address.matches(Regex("[A-Z]{1,3}[0-9]+"))) { "XLSX 单元格地址无效" }
                            col=address.takeWhile { it.isLetter() }.fold(0) { v,c -> v*26+c.code-'A'.code+1 }-1
                            require(col in 0..63 && col>=cells.size) { "XLSX 列数或单元格顺序无效" }
                            while(cells.size<=col)cells.add("")
                            kind=a.getValue("t") ?: "n";value.setLength(0);formula=false
                        }
                        "f" -> formula=true
                        "rPh" -> phonetic=true
                        "v","t" -> reading=!phonetic
                    }
                }
                override fun characters(ch:CharArray,start:Int,length:Int) {
                    if(reading) { value.append(ch,start,length);require(value.length<=32_768) { "XLSX 单元格过长" } }
                }
                override fun endElement(uri:String,local:String,qName:String) {
                    when(local) {
                        "v","t" -> reading=false
                        "rPh" -> phonetic=false
                        "c" -> {
                            val raw=value.toString()
                            val decoded=when {
                                formula -> "[不支持公式]"
                                kind=="s" -> strings.getOrNull(raw.toIntOrNull() ?: -1) ?: throw IllegalArgumentException("XLSX 文本引用无效")
                                kind in setOf("n","inlineStr","str","d","") -> raw
                                else -> "[不支持的单元格类型]"
                            }
                            cellChars+=decoded.length;require(cellChars<=8*1024*1024) { "XLSX 表格文本过大" }
                            cells[col]=decoded
                        }
                        "row" -> if(cells.any { it.isNotBlank() })rows.add(Row(number,cells))
                    }
                }
            })
            Table(rows,date1904)
        }
    }

    private fun xml(bytes:ByteArray,handler:DefaultHandler2) {
        val reader=SAXParserFactory.newInstance().apply { isNamespaceAware=true }.newSAXParser().xmlReader
        reader.setFeature("http://xml.org/sax/features/external-general-entities",false)
        reader.setFeature("http://xml.org/sax/features/external-parameter-entities",false)
        reader.entityResolver=org.xml.sax.EntityResolver { _,_ -> throw SAXException("不支持外部 XML 引用") }
        reader.setProperty("http://xml.org/sax/properties/lexical-handler",object:DefaultHandler2() {
            override fun startDTD(name:String?,publicId:String?,systemId:String?) { throw SAXException("不支持 XML 文档类型声明") }
        })
        reader.contentHandler=handler
        try { reader.parse(InputSource(bytes.inputStream())) }
        catch(error:SAXException) { throw IllegalArgumentException("XLSX XML 无效或含外部引用",error) }
    }
}
