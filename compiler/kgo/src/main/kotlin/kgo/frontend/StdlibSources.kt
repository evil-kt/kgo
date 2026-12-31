// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

package kgo.frontend

import dev.evilkt.kmr.compiler.Source

/**
 * The gokotlin stdlib sources, copied from `stdlib/src` into this module's resources by toolchain/compiler.py
 * (`gokotlin-stdlib/index.txt` lists the relative paths; a jar cannot be listed portably).
 */
object StdlibSources {
    const val PREFIX = "<stdlib>/"
    private const val ROOT = "gokotlin-stdlib/"

    /** Relative paths such as `kotlin/Any.kt`, sorted. */
    fun paths(): List<String> {
        val index = resource(ROOT + "index.txt") ?: error("stdlib resources missing from the classpath ($ROOT" + "index.txt)")
        return index.lines().map { it.trim() }.filter { it.isNotEmpty() }.sorted()
    }

    // An added extension can change the type and behavior of an existing
    // call without a source edit, e.g. StateFlow.onSubscription. Select
    // these declarations before FIR resolves overloads. The runtime and
    // the compiler's own JVM class path are identical for both selections.
    private val additionalExtensions = setOf(
        "kotlinx/coroutines/DeferredViews.kt",
        "kotlinx/coroutines/channels/ConsumeTo.kt",
        "kotlinx/coroutines/flow/SharingExtensions.kt",
        "kotlinx/coroutines/flow/Terminals.kt",
    )

    /** The current source profile controls resolution and version-specific
     * runtime entry points. The application needs no environment variable. */
    val legacyCoroutines: Boolean
        get() = when (val value = System.getenv("KGO_COROUTINES_API").orEmpty()) {
            "", "1.11.0" -> false
            "1.8.0" -> true
            else -> error("Unsupported KGO_COROUTINES_API '$value'. Choose 1.8.0 or 1.11.0.")
        }

    internal fun files(): List<Source> {
        val legacy = legacyCoroutines
        return paths().filterNot { legacy && it in additionalExtensions }.map {
            Source(PREFIX + it, resource(ROOT + it) ?: error("stdlib resource missing: $it"))
        }
    }

    private fun resource(name: String): String? =
        StdlibSources::class.java.classLoader.getResourceAsStream(name)?.use { it.readBytes().toString(Charsets.UTF_8) }
}
