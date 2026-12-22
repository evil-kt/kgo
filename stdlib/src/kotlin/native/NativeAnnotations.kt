package kotlin.native

import kotlin.annotation.AnnotationTarget.*
import kotlin.experimental.ExperimentalObjCEnum
import kotlin.experimental.ExperimentalObjCName
import kotlin.experimental.ExperimentalObjCRefinement

// These optional annotations preserve shared declarations. Foreign export
// and Objective-C naming are specific to the Kotlin/Native target.
@Target(FUNCTION)
public annotation class CName(val externName:String = "", val shortName:String = "")

@RequiresOptIn
@Retention(AnnotationRetention.BINARY)
public annotation class FreezingIsDeprecated

@Target(CLASS, PROPERTY, VALUE_PARAMETER, FUNCTION)
@ExperimentalObjCName
public annotation class ObjCName(val name:String = "", val swiftName:String = "", val exact:Boolean = false)

@Target(CLASS)
@ExperimentalObjCEnum
public annotation class ObjCEnum(val name:String = "", val swiftName:String = "") {
    @Target(PROPERTY)
    public annotation class EntryName(val name:String, val swiftName:String = "")
}

@Target(ANNOTATION_CLASS)
@ExperimentalObjCRefinement
public annotation class HidesFromObjC()

@Target(PROPERTY, FUNCTION, CLASS)
@ExperimentalObjCRefinement
public annotation class HiddenFromObjC()

@Target(ANNOTATION_CLASS)
@ExperimentalObjCRefinement
public annotation class RefinesInSwift()

@Target(PROPERTY, FUNCTION)
@ExperimentalObjCRefinement
public annotation class ShouldRefineInSwift()
