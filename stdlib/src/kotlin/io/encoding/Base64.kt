@file:Suppress("NON_ABSTRACT_FUNCTION_WITH_NO_BODY", "MUST_BE_INITIALIZED_OR_BE_ABSTRACT", "MUST_BE_INITIALIZED")
package kotlin.io.encoding
import gokotlin.internal.GoIntrinsic
import gokotlin.internal.GoRuntime

@RequiresOptIn(level = RequiresOptIn.Level.WARNING)
public annotation class ExperimentalEncodingApi

@GoRuntime("Base64")
public open class Base64 private constructor() {
    public enum class PaddingOption { PRESENT, ABSENT, PRESENT_OPTIONAL, ABSENT_OPTIONAL }
    @get:GoIntrinsic("\$0.Padding()")
    internal val paddingOption: PaddingOption
    @get:GoIntrinsic("\$0.LineLength() > 0")
    internal val isMimeScheme: Boolean
    @get:GoIntrinsic("\$0.LineLength()")
    internal val mimeLineLength: Int
    @GoIntrinsic("\$0.EncodeSize(\$1)")
    internal fun encodeSize(sourceSize: Int): Int
    @GoIntrinsic("\$0.DecodeSize(\$1, \$2, \$3)")
    internal fun decodeSize(source: ByteArray, startIndex: Int, endIndex: Int): Int

    @GoIntrinsic("\$0.WithPadding(\$1)")
    public fun withPadding(option: PaddingOption): Base64
    @GoIntrinsic("\$0.Encode(\$1, \$2, \$3)")
    public fun encode(source:ByteArray, startIndex:Int=0, endIndex:Int=source.size):String
    @GoIntrinsic("\$0.EncodeBytes(\$1, \$2, \$3)")
    public fun encodeToByteArray(source:ByteArray,startIndex:Int=0,endIndex:Int=source.size):ByteArray
    @GoIntrinsic("\$0.EncodeInto(\$1, \$2, \$3, \$4, \$5)")
    public fun encodeIntoByteArray(source:ByteArray,destination:ByteArray,destinationOffset:Int=0,startIndex:Int=0,endIndex:Int=source.size):Int
    @GoIntrinsic("`github.com/evil-kt/kgo/rt`.EncodeIntoAppendable(\$0, \$1, \$2, \$3, \$4)")
    public fun <A:Appendable> encodeToAppendable(source:ByteArray,destination:A,startIndex:Int=0,endIndex:Int=source.size):A
    @GoIntrinsic("\$0.DecodeBytes(\$1, \$2, \$3)")
    public fun decode(source:ByteArray,startIndex:Int=0,endIndex:Int=source.size):ByteArray
    @GoIntrinsic("\$0.DecodeText(\$1, \$2, \$3)")
    public fun decode(source:CharSequence,startIndex:Int=0,endIndex:Int=source.length):ByteArray
    @GoIntrinsic("\$0.DecodeIntoBytes(\$1, \$2, \$3, \$4, \$5)")
    public fun decodeIntoByteArray(source:ByteArray,destination:ByteArray,destinationOffset:Int=0,startIndex:Int=0,endIndex:Int=source.size):Int
    @GoIntrinsic("\$0.DecodeIntoText(\$1, \$2, \$3, \$4, \$5)")
    public fun decodeIntoByteArray(source:CharSequence,destination:ByteArray,destinationOffset:Int=0,startIndex:Int=0,endIndex:Int=source.length):Int

    @GoRuntime("Base64", singleton="Base64Default")
    public companion object Default : Base64() {
        internal const val bytesPerGroup: Int = 3
        internal const val symbolsPerGroup: Int = 4
        @get:GoIntrinsic("(`github.com/evil-kt/kgo/rt`.Base64UrlSafe)")
        public val UrlSafe:Base64
        @get:GoIntrinsic("(`github.com/evil-kt/kgo/rt`.Base64Mime)")
        public val Mime:Base64
        @get:GoIntrinsic("(`github.com/evil-kt/kgo/rt`.Base64Pem)")
        public val Pem:Base64
    }
}
