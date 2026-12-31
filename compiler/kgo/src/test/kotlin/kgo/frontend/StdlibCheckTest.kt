// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

package kgo.frontend

import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** `:stdlib:checkStdlib`: the stdlib sources alone analyse and convert to IR with zero errors. */
class StdlibCheckTest {
    @Test
    fun `stdlib alone analyses without errors`() {
        val result = analyzeFiles(emptyList()) { assertTrue(it.userFiles.isEmpty()) }
        assertTrue(result.errors.isEmpty(), result.toString())
    }

    @Test
    fun `stdlib resources are present and complete`() {
        val paths = StdlibSources.paths()
        assertTrue("kotlin/Any.kt" in paths && "gokotlin/Intrinsics.kt" in paths, paths.toString())
    }
}
