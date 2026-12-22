fun main() {
    var i = 0
    outer@ while (i < 4) {
        i++
        var j = 0
        while (j < 4) {
            j++
            try {
                if (i == 1) throw IllegalArgumentException("skip")
                println(i * 10 + j)
            } catch (e: IllegalArgumentException) {
                continue@outer
            } finally {
                println("finally")
                if (i == 2 && j == 2) continue@outer
                if (i == 3) break@outer
            }
        }
    }
    println(i)
}
