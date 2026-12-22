@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY","NOTHING_TO_INLINE")
package kotlin.text
import gokotlin.internal.GoIntrinsic
import kotlin.ranges.IntRange
import kotlin.sequences.*

@Deprecated("Use uppercase()",level=DeprecationLevel.ERROR)
public inline fun String.toUpperCase():String = uppercase()
@Deprecated("Use lowercase()",level=DeprecationLevel.ERROR)
public inline fun String.toLowerCase():String = lowercase()

@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.TrimUnits(\$0,[]rune{\$1},true,true)")
public fun CharSequence.trim(vararg chars:Char):CharSequence
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.TrimUnits(\$0,[]rune{\$1},true,false)")
public fun CharSequence.trimStart(vararg chars:Char):CharSequence
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.TrimUnits(\$0,[]rune{\$1},false,true)")
public fun CharSequence.trimEnd(vararg chars:Char):CharSequence

public inline fun CharSequence.slice(indices:IntRange):CharSequence =
    if (indices.isEmpty()) "" else subSequence(indices.first,indices.last+1)
public inline fun String.slice(indices:IntRange):String =
    if (indices.isEmpty()) "" else substring(indices.first,indices.last+1)
public inline fun String.substring(range:IntRange):String = substring(range.first,range.last+1)
public inline fun CharSequence.substring(range:IntRange):String = substring(range.first,range.last+1)
public inline fun CharSequence.subSequence(range:IntRange):CharSequence = subSequence(range.first,range.last+1)
public inline fun String.removeRange(range:IntRange):String = removeRange(range.first,range.last+1)
public inline fun CharSequence.removeRange(range:IntRange):CharSequence = removeRange(range.first,range.last+1)
public inline fun String.replaceRange(range:IntRange,replacement:CharSequence):String = replaceRange(range.first,range.last+1,replacement)
public inline fun CharSequence.replaceRange(range:IntRange,replacement:CharSequence):CharSequence = replaceRange(range.first,range.last+1,replacement)
public inline fun String.removePrefix(prefix:CharSequence):String =
    if(startsWith(prefix)) substring(prefix.length) else this
public inline fun String.removeSuffix(suffix:CharSequence):String =
    if(endsWith(suffix)) substring(0,length-suffix.length) else this
@OverloadResolutionByLambdaReturnType
public inline fun String.replaceFirstChar(transform:(Char)->Char):String =
    if(isEmpty())this else transform(this[0]).toString()+substring(1)
public inline infix fun CharSequence?.contentEquals(other:CharSequence?):Boolean = contentEquals(other,false)

public inline fun <C:Appendable> CharSequence.filterTo(destination:C,predicate:(Char)->Boolean):C {
    for(c in this)if(predicate(c))destination.append(c)
    return destination
}
public inline fun <C:Appendable> CharSequence.filterNotTo(destination:C,predicate:(Char)->Boolean):C =
    filterTo(destination){!predicate(it)}
public inline fun <C:Appendable> CharSequence.filterIndexedTo(destination:C,predicate:(Int,Char)->Boolean):C {
    var i=0
    for(c in this)if(predicate(i++,c))destination.append(c)
    return destination
}
public inline fun <R:Any,C:MutableCollection<in R>> CharSequence.mapNotNullTo(destination:C,transform:(Char)->R?):C{
    for(c in this){
        val v=transform(c)
        if(v!=null)destination.add(v)
    }
    return destination
}
public inline fun <R:Any,C:MutableCollection<in R>> CharSequence.mapIndexedNotNullTo(destination:C,transform:(Int,Char)->R?):C{
    var i=0
    for(c in this){
        val v=transform(i++,c)
        if(v!=null)destination.add(v)
    }
    return destination
}
public inline fun <R> CharSequence.windowedSequence(size:Int,step:Int=1,partialWindows:Boolean=false,crossinline transform:(CharSequence)->R):Sequence<R> =
    windowedSequence(size,step,partialWindows).map { transform(it) }
public inline fun <R> CharSequence.chunkedSequence(size:Int,crossinline transform:(CharSequence)->R):Sequence<R> =
    windowedSequence(size,size,true,transform)
