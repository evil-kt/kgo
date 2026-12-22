fun main() {
    val v = KotlinVersion(2, 3, 4)
    println(v)
    println(v.isAtLeast(2, 4))
    println(v.isAtLeast(2, 3, 4))
    println(v > KotlinVersion(2,3))
    println(v.hashCode())
    println(v == KotlinVersion(2,3,4))
    println(KotlinVersion.CURRENT)
    try { KotlinVersion(256,2) } catch(e:IllegalArgumentException) {println("version range")}
    val l = lazy(LazyThreadSafetyMode.PUBLICATION) { 42 }
    println(l.isInitialized())
    println(l.toString())
    println(l.value)
    println(l.isInitialized())
    println(l)
    val now = lazyOf<String?>(null)
    println(now.isInitialized())
    println(now.value)
    var n=0
    val retry=lazy { n++; if(n<2) throw IllegalStateException("first"); n }
    try {println(retry.value)} catch(e:Exception){println(e.message)}
    println(retry.isInitialized())
    println(retry.value)
    val resource = AutoCloseable { println("closing") }
    println(resource.use { 42 })
    try {
        AutoCloseable { throw IllegalArgumentException("close") }.use { throw IllegalStateException("body") }
    } catch(e:Exception) {
        println(e.message)
        println(e.suppressedExceptions.first().message)
    }
}
