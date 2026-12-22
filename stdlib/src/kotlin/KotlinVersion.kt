@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY","NON_MEMBER_FUNCTION_NO_BODY","MUST_BE_INITIALIZED_OR_BE_ABSTRACT","MUST_BE_INITIALIZED")
package kotlin

import gokotlin.internal.GoRuntime
import gokotlin.internal.GoIntrinsic

@GoRuntime("KotlinVersion")
public class KotlinVersion : Comparable<KotlinVersion> {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewKotlinVersion(\$0,\$1,\$2)")
    public constructor(major:Int, minor:Int, patch:Int)
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewKotlinVersion(\$0,\$1,0)")
    public constructor(major:Int, minor:Int)
    @get:GoIntrinsic("\$0.Major")
    public val major:Int
    @get:GoIntrinsic("\$0.Minor")
    public val minor:Int
    @get:GoIntrinsic("\$0.Patch")
    public val patch:Int
    @GoIntrinsic("\$0.String()")
    override fun toString():String
    @GoIntrinsic("\$0.HashCode()")
    override fun hashCode():Int
    @GoIntrinsic("\$0.Equals(\$1)")
    override fun equals(other:Any?):Boolean
    @GoIntrinsic("\$0.CompareTo(\$1)")
    override fun compareTo(other:KotlinVersion):Int
    @GoIntrinsic("\$0.AtLeast(\$1,\$2,0)")
    public fun isAtLeast(major:Int,minor:Int):Boolean
    @GoIntrinsic("\$0.AtLeast(\$1,\$2,\$3)")
    public fun isAtLeast(major:Int,minor:Int,patch:Int):Boolean

    public companion object {
        public const val MAX_COMPONENT_VALUE:Int = 255
        @get:GoIntrinsic("(`github.com/evil-kt/kgo/rt`.CurrentKotlinVersion(2,5,0))")
        public val CURRENT:KotlinVersion
    }
}
