package kgo.kmr

import dev.evilkt.kmr.compiler.*
import dev.evilkt.kmr.k2.KlibCompiler
import dev.evilkt.kmr.k2.NativeFrontend
import kgo.frontend.GoLayout
import kgo.frontend.GoModule
import kgo.frontend.GoTarget

/** CLI and editor share the complete official K2 path, including Go checks. */
class KgoPlatform(
    private val goSources: Map<String, Source> = emptyMap(),
    private val plugins: (ModuleInput) -> List<FrontendExtension> = { emptyList() },
) : PlatformWithExtensions {
    override val id = "kgo"

    override fun prepare(input: ModuleInput): Contribution {
        require(input.languageVersion == null && input.apiVersion == null) {
            "Language and API versions are fixed by the selected kgo engine"
        }
        require(input.bindings.any { it.path == "bindings/GoStruct.kt" }) { "Missing GoStruct.kt binding" }
        return Contribution(headers = input.bindings)
    }

    override fun extensions(input: ModuleInput) = plugins(input)

    /** Consume the borrowed IR on the calling thread, inside the compiler session. */
    fun frontend(consume: ((GoModule, FrontendResult) -> Unit)? = null): Frontend =
        frontend(GoLayout(), GoProjections(goSources), consume)

    internal fun frontend(
        layout: GoLayout, projections: ProjectionProvider?,
        consume: ((GoModule, FrontendResult) -> Unit)?,
    ): Frontend {
        val compiler = KlibCompiler { input, headers -> GoTarget(input, headers, layout, projections) }
        return Frontend(Platforms(listOf(this)), NativeFrontend(compiler, consume))
    }
}
