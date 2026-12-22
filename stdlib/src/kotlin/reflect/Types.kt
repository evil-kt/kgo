@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY","NON_ABSTRACT_FUNCTION_WITH_NO_BODY","MUST_BE_INITIALIZED_OR_BE_ABSTRACT","MUST_BE_INITIALIZED")
package kotlin.reflect

import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime

@GoRuntime("KClassifier", pointer=false)
public interface KClassifier

@GoRuntime("KClass")
public interface KClass<T:Any>:KClassifier {
    @get:GoIntrinsic("\$0.SimpleName()")
    public val simpleName:String?
    @get:GoIntrinsic("\$0.QualifiedName()")
    public val qualifiedName:String?
    @GoIntrinsic("\$0.IsInstance(\$1)")
    public fun isInstance(value:Any?):Boolean
    @GoIntrinsic("\$0.Equals(\$1)")
    override fun equals(other:Any?):Boolean
    @GoIntrinsic("\$0.HashCode()")
    override fun hashCode():Int
    @GoIntrinsic("\$0.String()")
    override fun toString():String
}
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.CastToken[\$T0](\$0,\$1)")
public fun <T:Any> KClass<T>.cast(value:Any?):T
@GoIntrinsic("`github.com/evil-kt/kgo/rt`.SafeToken[\$T0](\$0,\$1)", refTarget="`github.com/evil-kt/kgo/rt`.SafeTokenRef[\$T0](\$0,\$1)")
public fun <T:Any> KClass<T>.safeCast(value:Any?):T?

@GoRuntime("KType")
public interface KType {
    @get:GoIntrinsic("\$0.Classifier")
    public val classifier:KClassifier?
    @get:GoIntrinsic("\$0.Arguments")
    public val arguments:List<KTypeProjection>
    @get:GoIntrinsic("\$0.Nullable")
    public val isMarkedNullable:Boolean
    @GoIntrinsic("\$0.String()")
    override fun toString():String
}

public enum class KVariance { INVARIANT, IN, OUT }
@GoRuntime("KTypeParameter")
public interface KTypeParameter: KClassifier {
    @get:GoIntrinsic("\$0.Name")
    public val name:String
    @get:GoIntrinsic("\$0.Bounds")
    public val upperBounds:List<KType>
    @get:GoIntrinsic("\$0.Variance")
    public val variance:KVariance
    @get:GoIntrinsic("\$0.Reified")
    public val isReified:Boolean
}

@GoRuntime("KTypeProjection")
public class KTypeProjection {
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.NewTypeProjection(\$0,\$1)")
    public constructor(variance:KVariance?,type:KType?)
    @get:GoIntrinsic("\$0.Variance")
    public val variance:KVariance?
    @get:GoIntrinsic("\$0.Type")
    public val type:KType?
    @GoIntrinsic("\$0.String()")
    public override fun toString():String
    @GoIntrinsic("\$0.Variance")
    public operator fun component1():KVariance?
    @GoIntrinsic("\$0.Type")
    public operator fun component2():KType?

    public inline fun copy(variance: KVariance? = this.variance, type: KType? = this.type): KTypeProjection =
        KTypeProjection(variance, type)

    public companion object {
        @get:GoIntrinsic("(`github.com/evil-kt/kgo/rt`.StarProjection)")
        public val STAR:KTypeProjection
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ProjectType(0,\$0)")
        public fun invariant(type:KType):KTypeProjection
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ProjectType(1,\$0)")
        public fun contravariant(type:KType):KTypeProjection
        @GoIntrinsic("`github.com/evil-kt/kgo/rt`.ProjectType(2,\$0)")
        public fun covariant(type:KType):KTypeProjection
    }
}

@PublishedApi internal fun <T> typeToken(): KType
public inline fun <reified T> typeOf():KType = typeToken<T>()
