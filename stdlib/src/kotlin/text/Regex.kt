@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "NON_MEMBER_FUNCTION_NO_BODY", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT","MUST_BE_INITIALIZED")
package kotlin.text

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime
import kotlin.sequences.Sequence

public enum class RegexOption {
    IGNORE_CASE, MULTILINE, LITERAL, UNIX_LINES, COMMENTS, DOT_MATCHES_ALL, CANON_EQ
}

@GoRuntime("Regex")
public class Regex {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewRegex(\$0, nil)")
    public constructor(pattern:String)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.RegexWithOption(\$0,\$1)")
    public constructor(pattern:String,option:RegexOption)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.RegexWithOptions(\$0,\$1)")
    public constructor(pattern:String,options:Set<RegexOption>)
    @get:GoIntrinsic("\$0.Pattern")
    public val pattern:String
    @get:GoIntrinsic("\$0.Options()")
    public val options:Set<RegexOption>
    @GoIntrinsic("\$0.String()")
    public override fun toString():String
    @GoIntrinsic("\$0.Entire(\$1)")
    public fun matchEntire(input:CharSequence):MatchResult?
    @GoIntrinsic("\$0.Matches(\$1)")
    public infix fun matches(input:CharSequence):Boolean
    @GoIntrinsic("\$0.At(\$1,\$2)")
    public fun matchAt(input:CharSequence,index:Int):MatchResult?
    @GoIntrinsic("\$0.At(\$1,\$2) != nil")
    public fun matchesAt(input:CharSequence,index:Int):Boolean
    @GoIntrinsic("\$0.Contains(\$1)")
    public fun containsMatchIn(input:CharSequence):Boolean
    @GoIntrinsic("\$0.Replace(\$1,\$2,false)")
    public fun replace(input:CharSequence,replacement:String):String
    @GoIntrinsic("\$0.Replace(\$1,\$2,true)")
    public fun replaceFirst(input:CharSequence,replacement:String):String
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.TransformRegex(\$0,\$1,\$2)")
    public fun replace(input:CharSequence,transform:(MatchResult)->CharSequence):String
    @GoIntrinsic("\$0.Find(\$1,\$2)")
    public fun find(input:CharSequence,startIndex:Int=0):MatchResult?
    @GoIntrinsic("\$0.All(\$1,\$2)")
    public fun findAll(input:CharSequence,startIndex:Int=0):Sequence<MatchResult>
    @GoIntrinsic("\$0.Split(\$1,\$2)")
    public fun split(input:CharSequence,limit:Int=0):List<String>
    @GoIntrinsic("\$0.SplitSeq(\$1,\$2)")
    public fun splitToSequence(input:CharSequence,limit:Int=0):Sequence<String>
    public companion object {
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.RegexWithOption(\$0,`github.com/evil-kt/kgo/rt`.RegexOptionLiteral)")
        public fun fromLiteral(literal:String):Regex
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.EscapeRegex(\$0)")
        public fun escape(literal:String):String
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.EscapeReplacement(\$0)")
        public fun escapeReplacement(literal:String):String
    }
}

@GoRuntime("MatchGroup")
public class MatchGroup private constructor() {
    @get:GoIntrinsic("\$0.Value")
    public val value:String
    @get:GoIntrinsic("\$0.Range")
    public val range:IntRange
}

@GoRuntime("MatchGroups")
public interface MatchGroupCollection:Collection<MatchGroup?> {
    @get:GoIntrinsic("\$0.Size()")
    public override val size:Int
    @GoIntrinsic("\$0.Get(\$1)")
    public operator fun get(index:Int):MatchGroup?
    @GoIntrinsic("\$0.Named(\$1)")
    public operator fun get(name:String):MatchGroup?
    @GoIntrinsic("\$0.Iterator()")
    public override operator fun iterator():Iterator<MatchGroup?>
}
@GoRuntime("MatchGroups")
public interface MatchNamedGroupCollection:MatchGroupCollection {
    @GoIntrinsic("\$0.Named(\$1)")
    public override operator fun get(name:String):MatchGroup?
}

@GoRuntime("RegexMatch")
public interface MatchResult {
    @get:GoIntrinsic("\$0.Range()")
    public val range:IntRange
    @get:GoIntrinsic("\$0.Part(0)")
    public val value:String
    @get:GoIntrinsic("\$0.Groups()")
    public val groups:MatchGroupCollection
    @get:GoIntrinsic("\$0.GroupValues()")
    public val groupValues:List<String>
    @get:GoIntrinsic("\$0")
    public val destructured:Destructured
    @GoIntrinsic("\$0.Next()")
    public fun next():MatchResult?
    @GoRuntime("RegexMatch")
    public class Destructured private constructor(){
        @get:GoIntrinsic("\$0")
        public val match:MatchResult
        @GoIntrinsic("\$0.Part(1)")
        public operator fun component1():String
        @GoIntrinsic("\$0.Part(2)")
        public operator fun component2():String
        @GoIntrinsic("\$0.Part(3)")
        public operator fun component3():String
        @GoIntrinsic("\$0.Part(4)")
        public operator fun component4():String
        @GoIntrinsic("\$0.Part(5)")
        public operator fun component5():String
        @GoIntrinsic("\$0.Part(6)")
        public operator fun component6():String
        @GoIntrinsic("\$0.Part(7)")
        public operator fun component7():String
        @GoIntrinsic("\$0.Part(8)")
        public operator fun component8():String
        @GoIntrinsic("\$0.Part(9)")
        public operator fun component9():String
        @GoIntrinsic("\$0.Part(10)")
        public operator fun component10():String
        @GoIntrinsic("\$0.GroupValues()[1:]")
        public fun toList():List<String>
    }
}
public inline fun String.toRegex():Regex = Regex(this)
public inline fun String.toRegex(option:RegexOption):Regex = Regex(this,option)
public inline fun String.toRegex(options:Set<RegexOption>):Regex = Regex(this,options)
public inline infix fun CharSequence.matches(regex:Regex):Boolean = regex.matches(this)
public inline operator fun CharSequence.contains(regex:Regex):Boolean = regex.containsMatchIn(this)
public inline fun CharSequence.replace(regex:Regex,replacement:String):String = regex.replace(this,replacement)
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.TransformRegex(\$1,\$0,\$2)")
public fun CharSequence.replace(regex:Regex,transform:(MatchResult)->CharSequence):String
public inline fun CharSequence.replaceFirst(regex:Regex,replacement:String):String = regex.replaceFirst(this,replacement)
public inline fun CharSequence.split(regex:Regex,limit:Int=0):List<String> = regex.split(this,limit)
public inline fun CharSequence.splitToSequence(regex:Regex,limit:Int=0):Sequence<String> = regex.splitToSequence(this,limit)
