package gokotlin.frontend

import org.jetbrains.kotlin.KtSourceFile
import org.jetbrains.kotlin.fir.types.ConeKotlinType
import org.jetbrains.kotlin.fir.types.ConeReceiverInfo
import org.jetbrains.kotlin.ir.evaluation.wasInlined
import org.jetbrains.kotlin.ir.expressions.IrConst

internal interface DriverSourceFile : KtSourceFile {
    override val extension: String get() = name.substringAfterLast('.', "")
}

internal val IrConst.wasInlinedByFrontend: Boolean? get() = wasInlined

/** Receiver parameter of FirErrors.UNRESOLVED_REFERENCE for this K2 version. */
internal fun unresolvedReceiver(value: Any?): ConeKotlinType? = (value as? ConeReceiverInfo)?.type
