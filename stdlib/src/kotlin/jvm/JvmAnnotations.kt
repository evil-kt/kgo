package kotlin.jvm

import kotlin.annotation.AnnotationTarget.*

// Optional declarations used by shared Kotlin sources. These annotations
// describe JVM projection. Go API names and calling conventions are chosen
// by the Go backend. Volatile is handled by the native property lowering.

@Target(FUNCTION, CONSTRUCTOR)
public annotation class JvmOverloads()

@Target(FUNCTION, PROPERTY, PROPERTY_GETTER, PROPERTY_SETTER)
public annotation class JvmStatic()

@Target(FILE, FUNCTION, PROPERTY_GETTER, PROPERTY_SETTER)
public annotation class JvmName(val name: String)

@Target(FILE)
public annotation class JvmMultifileClass()

@Target(CLASS)
@Retention(AnnotationRetention.BINARY)
public annotation class ImplicitlyActualizedByJvmDeclaration()

@Target(FIELD)
public annotation class JvmField()

@Target(FILE, FUNCTION, PROPERTY_GETTER, PROPERTY_SETTER, FIELD)
public annotation class JvmSynthetic()

@Target(CLASS, FUNCTION, PROPERTY, TYPE)
@Retention(AnnotationRetention.BINARY)
public annotation class JvmSuppressWildcards(val suppress: Boolean = true)

@Target(TYPE)
@Retention(AnnotationRetention.BINARY)
public annotation class JvmWildcard()

@Target(CLASS)
@Retention(AnnotationRetention.BINARY)
public annotation class JvmInline()

@Target(CLASS)
public annotation class JvmRecord()

@Target(FIELD)
@Retention(AnnotationRetention.SOURCE)
public annotation class Volatile()

@Target(FIELD)
@Retention(AnnotationRetention.SOURCE)
public annotation class Transient()

@Target(FUNCTION, CONSTRUCTOR, PROPERTY_GETTER, PROPERTY_SETTER, CLASS)
public annotation class Strictfp()

@Deprecated("JVM monitors are unavailable on Kotlin/Go. Use an explicit lock.")
@Target(FUNCTION, PROPERTY_GETTER, PROPERTY_SETTER)
@Retention(AnnotationRetention.SOURCE)
public annotation class Synchronized()

@Target(EXPRESSION)
@Retention(AnnotationRetention.SOURCE)
public annotation class JvmSerializableLambda()

@Target(FUNCTION, CONSTRUCTOR, PROPERTY_GETTER, PROPERTY_SETTER, CLASS)
public annotation class JvmExposeBoxed(val jvmName: String = "")
