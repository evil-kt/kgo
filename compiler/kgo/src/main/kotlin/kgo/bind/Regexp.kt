// Host implementation of the small regexp subset used by the shared stub emitter.
package go.regexp

class Regexp(pattern:String) {
    private val regex=Regex(pattern)
    fun matchString(value:String)=regex.containsMatchIn(value)
    fun replaceAllLiteralString(value:String,replacement:String)=regex.replace(value) { replacement }
    fun findStringIndex(value:String):IntArray {
        val range=regex.find(value)?.range ?:return intArrayOf()
        return intArrayOf(range.first, range.last + 1)
    }
}
fun mustCompile(pattern:String)=Regexp(pattern)
