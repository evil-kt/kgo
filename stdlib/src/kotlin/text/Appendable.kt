@file:Suppress("NOTHING_TO_INLINE")
package kotlin.text
import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime

@GoRuntime("Appendable",pointer=false)
public interface Appendable{
    @GoIntrinsic("\$0.KAppendChar(\$1)")
    public fun append(value:Char):Appendable
    @GoIntrinsic("\$0.KAppendText(\$1)")
    public fun append(value:CharSequence?):Appendable
    @GoIntrinsic("\$0.KAppendRange(\$1,\$2,\$3)")
    public fun append(value:CharSequence?,startIndex:Int,endIndex:Int):Appendable

}

public inline fun <T:Appendable> T.appendRange(value:CharSequence,startIndex:Int,endIndex:Int):T{
    append(value,startIndex,endIndex)
    return this
}
public inline fun <T:Appendable> T.append(vararg value:CharSequence?):T{
    for (part in value)append(part)
    return this
}
public inline fun Appendable.appendLine():Appendable = append('\n')
public inline fun Appendable.appendLine(value:CharSequence?):Appendable = append(value).append('\n')
public inline fun Appendable.appendLine(value:Char):Appendable = append(value).append('\n')

public inline fun StringBuilder.append(vararg value:String?):StringBuilder {
    for (part in value)append(part)
    return this
}
public inline fun StringBuilder.append(vararg value:Any?):StringBuilder {
    for (part in value)append(part)
    return this
}
