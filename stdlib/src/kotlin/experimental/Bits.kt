package kotlin.experimental

@RequiresOptIn
public annotation class ExperimentalTypeInference

public inline infix fun Byte.and(other:Byte):Byte = (toInt() and other.toInt()).toByte()
public inline infix fun Byte.or(other:Byte):Byte = (toInt() or other.toInt()).toByte()
public inline infix fun Byte.xor(other:Byte):Byte = (toInt() xor other.toInt()).toByte()
public inline fun Byte.inv():Byte = toInt().inv().toByte()
public inline infix fun Short.and(other:Short):Short = (toInt() and other.toInt()).toShort()
public inline infix fun Short.or(other:Short):Short = (toInt() or other.toInt()).toShort()
public inline infix fun Short.xor(other:Short):Short = (toInt() xor other.toInt()).toShort()
public inline fun Short.inv():Short = toInt().inv().toShort()
