package kgo

import java.nio.file.Files
import java.nio.file.Path

// Header-only entry point for IDE clients. Share the exact same generator,
// model and SDK configuration as the compiler, even for broken user bodies.
fun main(args: Array<String>) {
    val work = Path.of(args.single())
    val sources = Files.readAllLines(work.resolve("sources.txt")).map(Path::of)
    val imports = Files.readAllLines(work.resolve("imports.txt")).associate { item ->
        val stub = work.resolve(item)
        Files.readString(stub.resolveSibling("path.txt")) to stub
    }
    val rendered = ExtensionBindings.forSources(sources, work, imports)
    Files.write(work.resolve("replaced.txt"), rendered.replaced.map { it.fileName.toString() })
}
