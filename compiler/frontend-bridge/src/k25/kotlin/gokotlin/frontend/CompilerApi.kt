package gokotlin.frontend

import org.jetbrains.kotlin.KtSourceFile
import org.jetbrains.kotlin.ir.evaluation.wasInlined
import org.jetbrains.kotlin.ir.expressions.IrConst

internal interface DriverSourceFile : KtSourceFile {
    override val extension: String get() = name.substringAfterLast('.', "")
}

internal val IrConst.wasInlinedByFrontend: Boolean? get() = wasInlined
