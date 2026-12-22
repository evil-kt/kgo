package gokotlin.frontend

import org.jetbrains.kotlin.KtSourceFile
import org.jetbrains.kotlin.fir.pipeline.wasInlined
import org.jetbrains.kotlin.ir.expressions.IrConst

internal interface DriverSourceFile : KtSourceFile

internal val IrConst.wasInlinedByFrontend: Boolean? get() = wasInlined
