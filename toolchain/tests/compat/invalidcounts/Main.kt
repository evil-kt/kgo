fun checkCount(n:Int) {
    val a=listOf(1,2,3)
    try {println(a.take(n))}catch(e:IllegalArgumentException){println(e.message)}
    try {println(a.drop(n))}catch(e:IllegalArgumentException){println(e.message)}
    try {println(a.takeLast(n))}catch(e:IllegalArgumentException){println(e.message)}
    try {println(a.dropLast(n))}catch(e:IllegalArgumentException){println(e.message)}
    try {println(a.filter {it>1}.take(n).map {it+1})}catch(e:IllegalArgumentException){println(e.message)}
    try {println(intArrayOf(2,3).dropLast(n))}catch(e:IllegalArgumentException){println(e.message)}
    try {println(intArrayOf(2,3).takeLast(n))}catch(e:IllegalArgumentException){println(e.message)}
    try {println("abc".take(n))}catch(e:IllegalArgumentException){println(e.message)}
    try {println("abc".dropLast(n))}catch(e:IllegalArgumentException){println(e.message)}
}
fun main(){
    checkCount(-1)
    checkCount(0)
    checkCount(8)
}
