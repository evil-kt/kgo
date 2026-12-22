import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

suspend fun render(message: String): String = withContext(Dispatchers.Main) {
    val label = withContext(Dispatchers.Default) { message.uppercase() }
    yield()
    "rendered $label"
}
