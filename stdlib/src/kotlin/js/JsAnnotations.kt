package kotlin.js

import kotlin.annotation.AnnotationTarget.*

// Markers for declarations shared with Kotlin/JS source sets. They do not
// request JavaScript name mangling or JavaScript output on this target.
@Target(CLASS, FUNCTION, PROPERTY, CONSTRUCTOR, PROPERTY_GETTER, PROPERTY_SETTER)
public annotation class JsName(val name: String)

@Target(FUNCTION)
public annotation class JsSymbol(val name: String)

@RequiresOptIn
@Retention(AnnotationRetention.BINARY)
public annotation class ExperimentalJsFileName

@Target(FILE)
@ExperimentalJsFileName
public annotation class JsFileName(val name: String)

@RequiresOptIn(level = RequiresOptIn.Level.WARNING)
@Retention(AnnotationRetention.BINARY)
public annotation class ExperimentalJsExport

@RequiresOptIn(level = RequiresOptIn.Level.WARNING)
@Retention(AnnotationRetention.BINARY)
public annotation class ExperimentalJsStatic

@Target(CLASS, PROPERTY, FUNCTION, FILE, TYPEALIAS)
@ExperimentalJsExport
public annotation class JsExport() {
    @Target(CLASS, PROPERTY, FUNCTION, CONSTRUCTOR, TYPEALIAS)
    public annotation class Ignore()

    @Target(CLASS, PROPERTY, FUNCTION)
    public annotation class Default()
}

@RequiresOptIn
@Retention(AnnotationRetention.BINARY)
public annotation class ExperimentalJsReflectionCreateInstance

@RequiresOptIn
@Target(CLASS, FUNCTION)
@Retention(AnnotationRetention.BINARY)
public annotation class ExperimentalJsCollectionsApi

@Target(FUNCTION, PROPERTY, PROPERTY_GETTER, PROPERTY_SETTER)
@ExperimentalJsStatic
public annotation class JsStatic()

@RequiresOptIn
@Retention(AnnotationRetention.BINARY)
public annotation class ExperimentalJsNoRuntime

@Target(CLASS)
@ExperimentalJsNoRuntime
public annotation class JsNoRuntime()
