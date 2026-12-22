@file:Suppress("NON_MEMBER_FUNCTION_NO_BODY")
package kotlin.text

import gokotlin.internal.GoIntrinsic

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.HexFormattedSize(\$0, \$1, \$2, \$3, \$4, \$5, \$6)")
internal fun formattedStringLength(
    numberOfBytes: Int, bytesPerLine: Int, bytesPerGroup: Int,
    groupSeparatorLength: Int, byteSeparatorLength: Int,
    bytePrefixLength: Int, byteSuffixLength: Int,
): Int

@GoIntrinsic("`github.com/evil-kt/kgo/rt`.HexParsedSize(\$0, \$1, \$2, \$3, \$4, \$5, \$6)")
internal fun parsedByteArrayMaxSize(
    stringLength: Int, bytesPerLine: Int, bytesPerGroup: Int,
    groupSeparatorLength: Int, byteSeparatorLength: Int,
    bytePrefixLength: Int, byteSuffixLength: Int,
): Int
