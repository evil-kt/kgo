import kotlin.go.GoSlice
import kotlin.go.goSliceOf

fun editWords(words: GoSlice<String>): GoSlice<String> {
    if (words.isNotEmpty()) words[0] = "edited"
    return words
}

fun editMatrix(rows: GoSlice<GoSlice<String>>): GoSlice<GoSlice<String>> {
    rows[0][0] = "edited"
    rows[1] = goSliceOf("second")
    return rows
}

fun sliceClass(value: Any?): String = when (value) {
    is GoSlice<*> -> "slice"
    is MutableList<*> -> "mutable"
    is List<*> -> "list"
    else -> "other"
}
