package kotlin.native.concurrent

@Deprecated("Native thread-local storage has no equivalent on Kotlin/Go.")
@Target(AnnotationTarget.PROPERTY, AnnotationTarget.CLASS)
public annotation class ThreadLocal()

@Deprecated("Native freezing has no effect on Kotlin/Go.")
@Target(AnnotationTarget.PROPERTY)
public annotation class SharedImmutable()
