// SPDX-License-Identifier: Apache-2.0
// Modified by the kgo contributors from gokotlin 0.12.0-alpha.

package kotlin

public interface Annotation

public annotation class ExtensionFunctionType

@Retention(AnnotationRetention.SOURCE)
@Target(
    AnnotationTarget.EXPRESSION, AnnotationTarget.TYPE, AnnotationTarget.TYPEALIAS, AnnotationTarget.TYPE_PARAMETER,
    AnnotationTarget.ANNOTATION_CLASS, AnnotationTarget.FILE, AnnotationTarget.CLASS, AnnotationTarget.FUNCTION,
    AnnotationTarget.PROPERTY, AnnotationTarget.VALUE_PARAMETER,
    AnnotationTarget.LOCAL_VARIABLE, AnnotationTarget.CONSTRUCTOR, AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.PROPERTY_SETTER, AnnotationTarget.FIELD,
)
public annotation class Suppress(vararg val names: String)

public annotation class ReplaceWith(val expression: String, vararg val imports: String)

public annotation class Deprecated(val message: String, val replaceWith: ReplaceWith = ReplaceWith(""), val level: DeprecationLevel = DeprecationLevel.WARNING)

public enum class DeprecationLevel { WARNING, ERROR, HIDDEN }

@Target(AnnotationTarget.TYPE)
public annotation class UnsafeVariance

/** The marker of a type-safe builder (S3-15): an implicit receiver of the same marker is not reachable from an inner lambda. Frontend only; no Go form. */
public annotation class DslMarker

/**
 * The frontend picks among overloads that differ only in the return type of a lambda argument (`sumOf { }` with an `Int`, `Long` or `Double`
 * selector) by the type of the lambda's last expression (P-10, Q78). K2 looks the annotation up by its class id, `kotlin.OverloadResolutionByLambdaReturnType`.
 */
@Target(AnnotationTarget.FUNCTION)
public annotation class OverloadResolutionByLambdaReturnType

/**
 * Makes an `internal` declaration usable from a public `inline` function (P-145, ADR-0045 #5): the inline body is compiled into the caller, in a dependency's case into another package of the
 * program. The frontend looks the annotation up by its class id, `kotlin.PublishedApi`. A project that depends on a library still cannot use its `@PublishedApi internal` declarations directly.
 */
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY, AnnotationTarget.CONSTRUCTOR)
public annotation class PublishedApi

/**
 * The name of a parameter of a function type (`(next: Renderer) -> Renderer`, P-334): the frontend puts it on the inferred type of a lambda for such a type and looks the
 * class up by its class id, `kotlin.ParameterName`. Documentation only: the Go func type has no parameter names.
 */
@Target(AnnotationTarget.TYPE)
public annotation class ParameterName(val name: String)

public annotation class SinceKotlin(val version: String)
public annotation class DeprecatedSinceKotlin(val warningSince: String = "", val errorSince: String = "", val hiddenSince: String = "")

@Target(AnnotationTarget.ANNOTATION_CLASS)
@Retention(AnnotationRetention.BINARY)
public annotation class RequiresOptIn(val message: String = "", val level: Level = Level.ERROR) {
    public enum class Level { WARNING, ERROR }
}
@Target(AnnotationTarget.CLASS, AnnotationTarget.ANNOTATION_CLASS, AnnotationTarget.PROPERTY,
        AnnotationTarget.LOCAL_VARIABLE, AnnotationTarget.VALUE_PARAMETER, AnnotationTarget.CONSTRUCTOR,
        AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.PROPERTY_SETTER,
        AnnotationTarget.EXPRESSION, AnnotationTarget.FILE, AnnotationTarget.TYPEALIAS)
@Retention(AnnotationRetention.SOURCE)
public annotation class OptIn(vararg val markerClass: kotlin.reflect.KClass<out Annotation>)
public annotation class SubclassOptInRequired(vararg val markerClass: kotlin.reflect.KClass<out Annotation>)
@RequiresOptIn(level = RequiresOptIn.Level.WARNING)
public annotation class ExperimentalUnsignedTypes
@RequiresOptIn(level = RequiresOptIn.Level.WARNING)
public annotation class ExperimentalStdlibApi
@RequiresOptIn(level = RequiresOptIn.Level.WARNING)
public annotation class ExperimentalMultiplatform
public annotation class BuilderInference
public annotation class ConsistentCopyVisibility
public annotation class ExposedCopyVisibility
public annotation class IgnorableReturnValue
public annotation class MustUseReturnValues
public annotation class ExperimentalContextParameters
public annotation class ExperimentalCollectionLiteralsApi
public annotation class ExperimentalValueClassesApi
public annotation class ExperimentalVersionOverloading
public annotation class ExperimentalSubclassOptIn
public annotation class WillBecomeValue
public annotation class ContextFunctionTypeParams(val count: Int)
