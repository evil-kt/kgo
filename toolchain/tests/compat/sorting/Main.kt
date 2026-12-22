fun main(){
    val words=listOf("33","a","9","n","24")
    println(words.sortedBy { it.toIntOrNull() })
    println(words.sortedByDescending { it.toIntOrNull() })
    println(words.asSequence().sortedBy { it.toIntOrNull() }.toList())
    val xs=words.toTypedArray()
    xs.sortBy { it.toIntOrNull() }
    println(xs.toList())
    xs.sortByDescending { it.toIntOrNull() }
    println(xs.toList())
    println(xs.sortedArrayWith(naturalOrder()).toList())
    xs.sortWith(reverseOrder(),1,4)
    println(xs.toList())
    println(intArrayOf(3,2,5,4).sortedBy { if(it%2==0)it else null })
    val names=mutableListOf("B","A","1","b")
    names.sortBy { it.toIntOrNull() }
    println(names)
    println(listOf("😀","\ue000","X").sorted())
}
