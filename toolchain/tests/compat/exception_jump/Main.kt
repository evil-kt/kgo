fun main() {
    var i = 0
    while (i < 5) {
        i++
        try {
            if (i == 1) continue
            if (i == 3) break
            println(i)
        } finally {
            println("finally")
        }
    }
}
