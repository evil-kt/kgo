package calc

import kotlin.test.*
import kotlinx.coroutines.*

class Arithmetic {
    private var seed = 0

    @BeforeTest
    fun prepare() {
        assertEquals(0, seed)
        seed = 20
    }

    @AfterTest
    fun cleanup() {
        assertEquals(20, seed)
        println("Kotlin cleanup")
    }

    @Test
    fun bridge() {
        assertEquals(42, twice(nextForTest(seed)))
    }

    @Test
    fun structured() = runBlocking {
        val doubled = async {
            yield()
            twice(seed)
        }
        assertEquals(40, doubled.await())
    }

    @Ignore
    @Test
    fun intentionallySkipped() {
        fail("an ignored test must not run")
    }
}

fun answerForGo(): Int = twice(21)
