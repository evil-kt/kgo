package kgo

import ANONYMOUS_INTERFACES
import BindPackage
import StructuralClient
import gokotlin.frontend.Pipeline
import java.nio.file.Files
import java.nio.file.Path
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtClass
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtPsiFactory
import org.jetbrains.kotlin.name.render
import stubLowerCamel

/**
 * Offer specific source types to K2, never an unconstrained Any overload.
 * PSI discovers candidates, not proofs. The backend checks resolved symbols,
 * parameter/return types and the actual method names before emitting a call.
 * The same pass runs for kgobind, including files with incomplete bodies.
 */
internal fun structuralClients(paths: List<Path>, packages: List<BindPackage>): Map<String, List<StructuralClient>> {
    val shapes = (packages + packages.flatMap { it.dependencies }).flatMap { p ->
        p.types.filter { it.kind == "interface" && it.methods.isNotEmpty() && it.typeParams.isEmpty() &&
            it.underlying?.sealed != true && it.underlying?.unions.isNullOrEmpty() }.map { t ->
            val id = if (p.path == ANONYMOUS_INTERFACES) t.name else p.path + "." + t.name
            id to t
        }
    }.distinctBy { it.first }
    if (shapes.isEmpty()) return emptyMap()
    val factory = KtPsiFactory(Pipeline.environment.project, false)
    val result = sortedMapOf<String, MutableSet<String>>()
    for (path in paths) {
        val source = factory.createFile(path.fileName.toString(), Files.readString(path))
        val pkg = source.packageFqName.render()
        for (cls in source.declarations.filterIsInstance<KtClassOrObject>()) {
            if (cls.name == null || cls.typeParameters.isNotEmpty() ||
                cls.hasModifier(KtTokens.PRIVATE_KEYWORD) || cls.hasModifier(KtTokens.INTERNAL_KEYWORD) ||
                cls is KtClass && (cls.isInterface() || cls.isEnum() || cls.isAnnotation())) continue
            val fqName = listOf(pkg, cls.nameAsSafeName.render()).filter(String::isNotEmpty).joinToString(".")
            val methods = cls.declarations.filterIsInstance<KtNamedFunction>().filter {
                it.receiverTypeReference == null && it.typeParameters.isEmpty() &&
                    !it.hasModifier(KtTokens.PRIVATE_KEYWORD) && !it.hasModifier(KtTokens.PROTECTED_KEYWORD) &&
                    !it.hasModifier(KtTokens.INTERNAL_KEYWORD) && !it.hasModifier(KtTokens.SUSPEND_KEYWORD)
            }
            for ((id, shape) in shapes) {
                if (shape.methods.isEmpty() || !shape.methods.all { m ->
                        methods.any { it.valueParameters.size == m.params.size &&
                            (it.name == stubLowerCamel(m.name) || it.name == m.name ||
                                m.name == "String" && it.name == "toString" && it.valueParameters.isEmpty() &&
                                    it.hasModifier(KtTokens.OVERRIDE_KEYWORD)) }
                    }) continue
                result.getOrPut(id) { sortedSetOf() }.add(fqName)
            }
        }
    }
    val names = result.values.flatten().distinct().sorted().mapIndexed { i, fq ->
        fq to StructuralClient(fq, "__KgoClient$i")
    }.toMap()
    return result.mapValues { (_, values) -> values.map { names.getValue(it) } }
}
