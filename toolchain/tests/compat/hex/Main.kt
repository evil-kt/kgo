@file:OptIn(ExperimentalUnsignedTypes::class)
fun main(){
    val a = byteArrayOf(0, 1, 42, -1, -128, 64, 15)
    println(a.toHexString())
    println(a.toHexString(HexFormat.UpperCase))
    println(a.toHexString(1, 4))
    println("002aFE".hexToByteArray().contentToString())
    val style = HexFormat {
        upperCase = true
        bytes {
            bytesPerGroup = 2
            bytesPerLine = 5
            byteSeparator = "."
            groupSeparator = " | "
            bytePrefix = "0x"
            byteSuffix = ";"
        }
        number {
            prefix = "#"
            suffix = "!"
            removeLeadingZeros = true
            minLength = 3
        }
    }
    val text = a.toHexString(style)
    println(text)
    println(text.replace("\n","\r\n").lowercase().hexToByteArray(style).contentEquals(a))
    println(42.toHexString(style))
    println("#0Ab!".hexToByte(style))
    println(0.toHexString())
    println((-1).toHexString())
    println((-2L).toHexString())
    println(ULong.MAX_VALUE.toHexString(HexFormat.UpperCase))
    println("0000ff".hexToUByte())
    println("ffff".hexToShort())
    println("80000000".hexToInt())
    println("ffffffff".hexToUInt())
    println("ffffffffffffffff".hexToLong())
    println("00f0ff".hexToUByteArray().toHexString())
    println(style.bytes.bytesPerGroup)
    println(style.number.removeLeadingZeros)
    println(style)
    for (bad in listOf("","-1","100","zz")) {
        try { println(bad.hexToByte()) } catch (e:NumberFormatException) { println("invalid") }
    }
    try { HexFormat { bytes.bytesPerLine = 0 } } catch (e:IllegalArgumentException) { println("invalid line") }
}
