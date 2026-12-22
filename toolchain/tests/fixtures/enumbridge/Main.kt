import flags.Flag
import kotlin.enums.enumEntries

fun loadAll(): Int = enumEntries<Flag>().sumOf { it.code }
fun match(input: Flag): String = when (input) {
    Flag.RED -> "red"
    Flag.BLUE -> "blue"
}
