// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

package gokotlin.frontend

import org.jetbrains.kotlin.ir.declarations.IrFile
import org.jetbrains.kotlin.ir.declarations.IrProperty
import org.jetbrains.kotlin.ir.expressions.IrConst
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.writeText

/** Preserve the constant values and widths computed by K2. */
class IntConstTest {
    @TempDir
    lateinit var dir: Path

    private fun analyze(text: String): FrontendResult =
        FrontendBridge.analyze(listOf(dir.resolve("c.kt").also { it.writeText(text) }), FrontendOptions(root = dir))

    private fun consts(text: String): Map<String, Any?> {
        val r = analyze(text)
        assertTrue(r is FrontendResult.Success, (r as? FrontendResult.Failure)?.diagnostics?.joinToString("\n").orEmpty())
        val file: IrFile = (r as FrontendResult.Success).userFiles.single()
        return file.declarations.filterIsInstance<IrProperty>().filter { it.isConst }
            .associate { it.name.asString() to (it.backingField?.initializer?.expression as IrConst).value }
    }

    @Test
    fun `arithmetic uses 32-bit Int even inside templates`() {
        val c = consts(
            """
            const val K = 2147483647 + 1
            const val K2 = K + 1
            const val SH = 1 shl 40
            const val SH31 = 1 shl 31
            const val MUL = 100000 * 100000
            const val LI = 3000000000L.toInt()
            const val S = "v=${'$'}K"
            """.trimIndent(),
        )
        assertEquals(Int.MIN_VALUE, c["K"])
        assertEquals(Int.MIN_VALUE + 1, c["K2"])
        assertEquals(256, c["SH"])
        assertEquals(Int.MIN_VALUE, c["SH31"])
        assertEquals(1410065408, c["MUL"])
        assertEquals(-1294967296, c["LI"])
        assertEquals("v=-2147483648", c["S"])
    }

    @Test
    fun `narrowing and unsigned shift preserve Int while Long stays wide`() {
        val c = consts(
            """
            const val A = 9223372036854775807L.toInt() + 1
            const val B = -1 ushr 1
            const val C = 7 / 2 + 7 % 4 + (5 and 3) + (5 or 3) + (5 xor 3) + 1.inv()
            const val D: Long = 3_000_000_000 * 4
            const val E = 2 + 3
            const val G = 1.5 * 2
            """.trimIndent(),
        )
        assertEquals(0, c["A"])
        assertEquals(Int.MAX_VALUE, c["B"])
        assertEquals(3L + 3 + 1 + 7 + 6 + -2, (c["C"] as Number).toLong())
        assertEquals(12000000000L, c["D"])
        assertEquals(5, c["E"]) // unchanged: still an Int-kind constant
        assertEquals(3.0, c["G"])
    }

    @Test
    fun `non-const expressions are untouched`() {
        val r = analyze("val a = 2147483647 + 1\nfun main() { println(1 shl 40) }\n")
        assertTrue(r is FrontendResult.Success)
    }

    @Test
    fun `floating point and string constants keep their kind`() {
        val c = consts("const val X = 1.5 * 2\nconst val S = \"a\" + \"b\"\nconst val B = true && false\nconst val L = 5L\n")
        assertEquals(3.0, c["X"])
        assertEquals("ab", c["S"])
    }
}
