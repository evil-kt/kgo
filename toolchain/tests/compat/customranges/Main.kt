class Span(override val start:Int, override val endInclusive:Int) : ClosedRange<Int>
class OddSpan(override val start:Int,override val endInclusive:Int) : ClosedRange<Int>{
    override operator fun contains(value:Int):Boolean =
        value % 2 != 0 && value >= start && value <= endInclusive
}
class Until(val lower:String,val upper:String) : OpenEndRange<String>{
    override val start:String get()=lower
    override val endExclusive:String get()=upper
}
class DecimalSpan(override val start:Double,override val endInclusive:Double):ClosedFloatingPointRange<Double>{
    override fun lessThanOrEquals(a:Double,b:Double):Boolean=a<=b
}
fun testClosed(span:ClosedRange<Int>){
    println(span.start)
    println(span.endInclusive)
    println(span.isEmpty())
    println(2 in span)
    println(3 in span)
}
fun main(){
    val simple=Span(1,4)
    println(2 in simple)
    println(simple.isEmpty())
    testClosed(simple)
    testClosed(Span(4,1))
    testClosed(OddSpan(1,5))
    val words:OpenEndRange<String> = Until("a","z")
    println("abc" in words)
    println("z" in words)
    println(words.start)
    println(words.endExclusive)
    val double:ClosedFloatingPointRange<Double> = DecimalSpan(1.0,2.0)
    println(2.0 in double)
    println(Double.NaN in double)
    println(double.isEmpty())
    println(12.coerceIn(simple))
}
