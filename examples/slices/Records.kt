import go.encoding.csv.newReader as csvReader
import go.io.Reader
import go.strings.newReader
import kotlin.go.GoSlice

// Go callers see [][]string. A nil slice is a valid, empty result.
fun records(text: String): GoSlice<GoSlice<String>> =
    csvReader(newReader(text)).readAllOrThrow()

fun renameFirst(rows: GoSlice<GoSlice<String>>, name: String) {
    rows[0][0] = name
}

// Both the outer slice and the current row are read through covariant views.
fun names(rows: List<List<String>>): String = rows.map { it[0] }.joinToString(", ")

private fun readOnlySlice(value: Any): Boolean = value !is MutableList<*> && value is GoSlice<*>

fun show(rows: GoSlice<GoSlice<String>>): String {
    val view: List<List<String>> = rows
    check(readOnlySlice(view))
    renameFirst(rows, "Grace")
    return names(view)
}
