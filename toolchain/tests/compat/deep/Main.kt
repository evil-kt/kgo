fun main() {
    val depth = DeepRecursiveFunction<Int,Int> { n ->
        if (n == 0) 0 else 1 + callRecursive(n-1)
    }
    println(depth(100000))
    val other = DeepRecursiveFunction<Int,String> { n ->
        if (n == 0) "bottom" else depth.callRecursive(n).toString()
    }
    println(other(0))
    println(other(321))
    var visited = 0
    val visit = DeepRecursiveFunction<Int,Unit> { n ->
        if (n>0) callRecursive(n-1)
        visited++
    }
    visit(5000)
    println(visited)
    val boom = DeepRecursiveFunction<Int,Int> { n ->
        if (n==0) throw IllegalStateException("bottom")
        try { 1+callRecursive(n-1) }
        catch(e:IllegalStateException){ 0 }
    }
    println(boom(300))
}
