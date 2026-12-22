import kotlin.comparisons.*

data class Row(val name:String,val rank:Int)

fun main(){
    val values = listOf(Row("b",3), Row("c",1), Row("a",3), Row("a",1))
    val byRank=compareBy<Row>({it.rank},{it.name})
    println(values.sortedWith(byRank))
    println(values.sortedWith(compareBy<Row> {it.rank}.thenByDescending {it.name}))
    println(values.sortedWith(compareBy<Row,String>(reverseOrder()){it.name}.thenBy {it.rank}))
    println(compareValuesBy(values[0],values[1]) {it.rank})
    println(compareValuesBy(values[0],values[2],{it.rank},{it.name}))
    println(compareValues(null,1))
    println(compareValues("z","c"))
    println(listOf<Int?>(4,null,3,2,null).sortedWith(nullsLast()))
    println(listOf<String?>(null,"a","z",null).sortedWith(nullsFirst(reverseOrder())))
    println(listOf(3,1,2).sortedWith(naturalOrder()))
    println(maxOf(3,9,1,-5,0))
    println(minOf("z","k","a"))
    println(maxOf(9u,21u,3u))
    println(minOf(1f,Float.NaN,2f))
    println(minOf(-0.0,0.0).toBits())
    println(maxOf(values[0], values[1], values[2], byRank))
    println(minOf(values[0], values[1], byRank))
    println(listOf("😀","\ue000").sortedWith(naturalOrder()))
}
