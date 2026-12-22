package kotlin

@Target(AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.SOURCE)
@MustBeDocumented
public annotation class EqualityBound(val bound: kotlin.reflect.KClass<*>)

@Target(AnnotationTarget.VALUE_PARAMETER)
@MustBeDocumented
public annotation class IntroducedAt(val version: String)

@Target(AnnotationTarget.ANNOTATION_CLASS)
@Retention(AnnotationRetention.BINARY)
@ExperimentalMultiplatform
public annotation class OptionalExpectation
