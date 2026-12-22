package gokotlin.backend.codegen

import gokotlin.goast.*

/** Target-specific operations. Only the joint compiler selects this ABI. */
internal object KotlinGoPrimitives {
    private val intOps = mapOf(
        "plus" to "Add", "minus" to "Sub", "times" to "Mul", "div" to "Div", "rem" to "Rem",
        "unaryMinus" to "Neg", "inc" to "Inc", "dec" to "Dec",
        "shl" to "Shl", "shr" to "Shr", "ushr" to "Ushr",
        "and" to "And", "or" to "Or", "xor" to "Xor", "inv" to "Inv",
    )

    fun integer(owner: String, member: String, result: String?): String? = when (result) {
        "kotlin.Int" -> when (owner) {
            "kotlin.Int", "kotlin.Byte", "kotlin.Short" -> intOps[member]
            "kotlin.Long" -> if (member == "toInt") "Narrow" else null
            "kotlin.UInt" -> if (member == "toInt") "UIntToInt" else null
            "kotlin.ULong" -> if (member == "toInt") "ULongToInt" else null
            "kotlin.Double", "kotlin.Float" -> if (member == "toInt") "FromFloat" else null
            else -> null
        }
        "kotlin.Char" -> when {
            owner=="kotlin.Int" && member=="toChar" -> "ToChar"
            owner=="kotlin.Char" -> when (member) {
                "plus" -> "CharAdd"
                "minus" -> "CharSub"
                "inc" -> "CharInc"
                "dec" -> "CharDec"
                else -> null
            }
            else -> null
        }
        "kotlin.UInt" -> when {
            member == "toUInt" -> when(owner) {
                "kotlin.Int", "kotlin.Byte", "kotlin.Short" -> "IntToUInt"
                "kotlin.Long" -> "LongToUInt"
                "kotlin.ULong" -> "ULongToUInt"
                "kotlin.Double", "kotlin.Float" -> "FloatToUInt"
                else -> null
            }
            else -> intOps[member]?.let { "U$it" }
        }
        "kotlin.Long" -> if (member in listOf("shl","shr","ushr")) intOps[member]?.let { "L$it" } else null
        "kotlin.ULong" -> if (member in listOf("shl","shr")) intOps[member]?.let { "UL$it" } else null
        else -> null
    }

    fun string(member: String): String? = when (member) {
        "<get-length>" -> "Length"
        "get" -> "CodeUnit"
        else -> null
    }

    fun call(name: String, args: List<Operand>, pos: SourcePos?, imports: ImportRegistry): GoExpr {
        val target = Selector(Ident(imports.use(Templates.RT + "/kgoabi")), name, pos)
        val values = args.map { arg ->
            when (arg.fq) {
                "kotlin.Byte", "kotlin.Short" -> Conversion(GoType.Named(null, "int"), arg.expr, pos)
                "kotlin.UByte", "kotlin.UShort" -> Conversion(GoType.Named(null, "uint"), arg.expr, pos)
                "kotlin.Float" -> Conversion(GoType.Named(null, "float64"), arg.expr, pos)
                else -> arg.expr
            }
        }
        return Call(target, values, pos = pos)
    }
}
