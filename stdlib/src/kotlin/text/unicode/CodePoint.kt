@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "MUST_BE_INITIALIZED", "FINAL_UPPER_BOUND")
package kotlin.text.unicode

import kotlin.contracts.*

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime

@RequiresOptIn(level=RequiresOptIn.Level.WARNING)
public annotation class ExperimentalUnicodeApi

@GoRuntime("CodePoint",pointer=false)
public value class CodePoint @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewCodePoint(\$0)") constructor(
    @get:GoIntrinsic("int(\$0)") public val code:Int
) : Comparable<CodePoint> {
    @get:GoIntrinsic("\$0.Size()")
    public val size:Int
    @get:GoIntrinsic("\$0 <= 65535")
    public val isBasic:Boolean
    @get:GoIntrinsic("\$0 > 65535")
    public val isSupplementary:Boolean
    @GoIntrinsic("\$0.Single()")
    public fun toSingleChar():Char
    @GoIntrinsic("\$0.Chars()")
    public fun toCharArray():CharArray
    @GoIntrinsic("\$0.Pair()")
    public fun toSurrogatePair():Pair<Char,Char>
    public inline fun <T> toSurrogatePair(action:(high:Char,low:Char)->T):T {
        contract { callsInPlace(action, InvocationKind.EXACTLY_ONCE) }
        val pair=toSurrogatePair()
        return action(pair.first,pair.second)
    }
    @GoIntrinsic("\$0.CompareTo(\$1)")
    public override fun compareTo(other:CodePoint):Int
    @GoIntrinsic("\$0.Plus(\$1)")
    public operator fun plus(other:Int):CodePoint
    @GoIntrinsic("int(\$0) - int(\$1)")
    public operator fun minus(other:CodePoint):Int
    @GoIntrinsic("\$0.Minus(\$1)")
    public operator fun minus(other:Int):CodePoint
    @GoIntrinsic("\$0.Plus(1)")
    public operator fun inc():CodePoint
    @GoIntrinsic("\$0.Minus(1)")
    public operator fun dec():CodePoint
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewPointRange(\$0,\$1)")
    public operator fun rangeTo(other:CodePoint):CodePointRange
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.PointUntil(\$0,\$1)")
    public operator fun rangeUntil(other:CodePoint):CodePointRange
    @GoIntrinsic("\$0.String()")
    public override fun toString():String

    public companion object {
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.CodePoint(\$0)")
        public fun fromChar(char:Char):CodePoint
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.DecodeSurrogatePair(\$0,\$1)")
        public fun fromSurrogatePair(high:Char,low:Char):CodePoint
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.IsSurrogatePair(\$0,\$1)")
        public fun isSurrogatePair(high:Char,low:Char):Boolean
        @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.CodePoint(0)")
        public val MIN_VALUE:CodePoint
        @get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.CodePoint(1114111)")
        public val MAX_VALUE:CodePoint
    }
}

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.WrapCodePoint(\$0)")
public fun Int.toCodePoint():CodePoint
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.CodePoint(\$0)")
public fun Char.toCodePoint():CodePoint
public inline fun <T:Appendable> T.appendCodePoint(value:CodePoint):T {
    if (value.isBasic) append(value.toSingleChar())
    else {
        val pair=value.toSurrogatePair()
        append(pair.first)
        append(pair.second)
    }
    return this
}
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.BuilderPoint(\$0,\$1,\$2,true,false)")
public fun StringBuilder.insertCodePointAt(index:Int,value:CodePoint):StringBuilder
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.BuilderPoint(\$0,\$1,\$2,false,false)")
public fun StringBuilder.setCodePointAt(index:Int,value:CodePoint):StringBuilder
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.BuilderPoint(\$0,\$1,0,false,true)")
public fun StringBuilder.deleteCodePointAt(index:Int):StringBuilder

@get:GoIntrinsic("`github.com/evil-kt/kgo/rt`.Category(rune(\$0))")
public val CodePoint.category:CharCategory get() = throw NotImplementedError("intrinsic")
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Category(rune(\$1)) == \$0")
public operator fun CharCategory.contains(codePoint:CodePoint):Boolean
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.Category(rune(\$0)) != 0")
public fun CodePoint.isDefined():Boolean
@GoIntrinsic("unicode.IsDigit(rune(\$0))")
public fun CodePoint.isDigit():Boolean
@GoIntrinsic("unicode.IsLetter(rune(\$0))")
public fun CodePoint.isLetter():Boolean
public inline fun CodePoint.isLetterOrDigit():Boolean = isLetter() || isDigit()
@GoIntrinsic("unicode.IsControl(rune(\$0))")
public fun CodePoint.isISOControl():Boolean
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.IsLowerCase(rune(\$0))")
public fun CodePoint.isLowerCase():Boolean
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.IsUpperCase(rune(\$0))")
public fun CodePoint.isUpperCase():Boolean
@GoIntrinsic("unicode.IsTitle(rune(\$0))")
public fun CodePoint.isTitleCase():Boolean
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.IsWhitespace(rune(\$0))")
public fun CodePoint.isWhitespace():Boolean
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Lower(rune(\$0))")
public fun CodePoint.lowercase():String
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Upper(rune(\$0))")
public fun CodePoint.uppercase():String
@GoIntrinsic("`github.com/evil-kt/kgo/rt/strutil`.Title(rune(\$0))")
public fun CodePoint.titlecase():String
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.CodePoint(unicode.ToLower(rune(\$0)))")
public fun CodePoint.lowercaseCodePoint():CodePoint
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.CodePoint(unicode.ToUpper(rune(\$0)))")
public fun CodePoint.uppercaseCodePoint():CodePoint
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.CodePoint(unicode.ToTitle(rune(\$0)))")
public fun CodePoint.titlecaseCodePoint():CodePoint

internal inline fun CodePoint.highSurrogate(): Char = toSurrogatePair().first
internal inline fun CodePoint.lowSurrogate(): Char = toSurrogatePair().second
