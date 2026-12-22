fun probe(x:Any?) {
    println(x is CharSequence)
    println((x as? CharSequence)?.length)
    if(x is CharSequence) println(x[0])
    println(CharSequence::class.isInstance(x))
}

fun main(){
    probe("test")
    probe(StringBuilder("greeting"))
    probe(123)
    probe(null)
    val x:String?="chars"
    val chars:CharSequence?=x
    println(chars!!.subSequence(0,2))
    val h:CharSequence=StringBuilder("x")
    println(Regex("x").replace(h){StringBuilder("new")})
    val v:List<CharSequence> = listOf("a",StringBuilder("bc"))
    println(v.map { it.length })
}
