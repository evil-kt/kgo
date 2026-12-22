package rt

// Kotlin exceptions have interface carriers and concrete storage types.
// A class literal and a dynamic lookup must use the same token: leaking a
// storage type here would break simpleName and reject subclasses in isInstance.
func throwableClass(value Throwable) *KClass {
	switch value.(type) {
	case *ThrowableBase:
		return ClassToken[Throwable]("kotlin.Throwable")
	case *ExceptionBase:
		return ClassToken[Exception]("kotlin.Exception")
	case *RuntimeExceptionBase:
		return ClassToken[RuntimeException]("kotlin.RuntimeException")
	case *IllegalArgumentExceptionBase:
		return ClassToken[IllegalArgumentException]("kotlin.IllegalArgumentException")
	case *NumberFormatExceptionBase:
		return ClassToken[NumberFormatException]("kotlin.NumberFormatException")
	case *IllegalStateExceptionBase:
		return ClassToken[IllegalStateException]("kotlin.IllegalStateException")
	case *ErrorBase:
		return ClassToken[Error]("kotlin.Error")
	case *AssertionErrorBase:
		return ClassToken[AssertionError]("kotlin.AssertionError")
	case *NotImplementedErrorBase:
		return ClassToken[NotImplementedError]("kotlin.NotImplementedError")
	case *LinkageErrorBase:
		return ClassToken[LinkageError]("kotlin.LinkageError")
	case *ExceptionInInitializerErrorBase:
		return ClassToken[ExceptionInInitializerError]("kotlin.ExceptionInInitializerError")
	case *NoClassDefFoundErrorBase:
		return ClassToken[NoClassDefFoundError]("kotlin.NoClassDefFoundError")
	case *NullPointerExceptionBase:
		return ClassToken[NullPointerException]("kotlin.NullPointerException")
	case *IndexOutOfBoundsExceptionBase:
		return ClassToken[IndexOutOfBoundsException]("kotlin.IndexOutOfBoundsException")
	case *ArithmeticExceptionBase:
		return ClassToken[ArithmeticException]("kotlin.ArithmeticException")
	case *ClassCastExceptionBase:
		return ClassToken[ClassCastException]("kotlin.ClassCastException")
	case *UnsupportedOperationExceptionBase:
		return ClassToken[UnsupportedOperationException]("kotlin.UnsupportedOperationException")
	case *NoSuchElementExceptionBase:
		return ClassToken[NoSuchElementException]("kotlin.NoSuchElementException")
	case *UninitializedPropertyAccessExceptionBase:
		return ClassToken[UninitializedPropertyAccessException]("kotlin.UninitializedPropertyAccessException")
	case *NoWhenBranchMatchedExceptionBase:
		return ClassToken[NoWhenBranchMatchedException]("kotlin.NoWhenBranchMatchedException")
	case *ConcurrentModificationExceptionBase:
		return ClassToken[ConcurrentModificationException]("kotlin.ConcurrentModificationException")
	case *GoErrorBase:
		return ClassToken[GoError]("kotlin.GoError")
	case *NegativeArraySizeExceptionBase:
		return ClassToken[NegativeArraySizeException]("kotlin.NegativeArraySizeException")
	case *CharacterCodingExceptionBase:
		return ClassToken[CharacterCodingException]("kotlin.text.CharacterCodingException")
	case *CancellationExceptionBase:
		return ClassToken[CancellationException]("kotlin.coroutines.cancellation.CancellationException")
	case *JobCancellationExceptionBase:
		return ClassToken[JobCancellationException]("kotlinx.coroutines.JobCancellationException")
	case *DispatchExceptionBase:
		return ClassToken[DispatchException]("kotlinx.coroutines.DispatchException")
	case *CompletionHandlerExceptionBase:
		return ClassToken[CompletionHandlerException]("kotlinx.coroutines.CompletionHandlerException")
	case *TimeoutCancellationExceptionBase:
		return ClassToken[TimeoutCancellationException]("kotlinx.coroutines.TimeoutCancellationException")
	case *UndeliveredElementExceptionBase:
		return ClassToken[UndeliveredElementException]("kotlinx.coroutines.internal.UndeliveredElementException")
	case *flowAbort:
		return ClassToken[AbortFlowException]("kotlinx.coroutines.flow.internal.AbortFlowException")
	case *ChildCancelledExceptionBase:
		return ClassToken[ChildCancelledException]("kotlinx.coroutines.flow.internal.ChildCancelledException")
	case *ClosedReceiveChannelExceptionBase:
		return ClassToken[ClosedReceiveChannelException]("kotlinx.coroutines.channels.ClosedReceiveChannelException")
	case *ClosedSendChannelExceptionBase:
		return ClassToken[ClosedSendChannelException]("kotlinx.coroutines.channels.ClosedSendChannelException")
	}
	return nil
}
