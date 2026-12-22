fun main() {
    val emoji = "🙂"
    val high = emoji.substring(0, 1)
    val low = emoji.substring(1)
    println(high)
    println(low)
    println(high + low)
    print(high[0])
    println(low[0])
    println(listOf(high, low))
    println(emoji.toCharArray().concatToString())
    println(high[0].code)
    println(low[0].code)
    println(high.encodeToByteArray().contentToString())
    val match = Regex("a").find("abc")!!
    println(match.toString().isNotEmpty())
    println(match.hashCode() == match.hashCode())
    println(match.equals(match))
}
