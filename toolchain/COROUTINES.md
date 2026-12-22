# Kotlin/Go 的挂起函数与结构化并发

从 [Go 调用挂起函数](../examples/structured) 和 [Kotlin 调用 Go 标准库](../examples/pipeline) 可以看到两个方向的边界。构建时 K2 运行在 JVM 上，应用执行时只用 Go 程序及其链接的运行时。

```sh
./kgo -C examples/structured run .
./kgo -C examples/structured test -race -count=20 ./...
./kgo -C examples/pipeline run .
./kgo -C examples/mainloop run .
./kgo -C examples/mainloop test -race -count=10 ./...
```

第一个程序输出 `total 21` 和 `cleanup complete`。Go 创建可取消的 `context.Context`，调用 Kotlin 的 `WaitForStop(ctx)`，等子任务确实进入等待后才取消。测试要求返回错误满足 `errors.Is(err, context.Canceled)`，且 Kotlin 子任务已经在 `finally` 内完成可挂起的清理。

## 挂起点如何运行

```kotlin
suspend fun load(id: Int): Int {
    val first = getPart(id)
    delay(10)
    return first + getPart(id + 1)
}
```

假设 `getPart` 也是挂起函数。编译器对三处调用分别记录恢复位置。第一段返回的 `first` 和形参 `id` 会被后续状态捕获，恢复时直接使用，已求值的参数不会重新调用。具体标签编号由编译器生成。

1. [IR 到 Go 的转换](../compiler/backend/src/main/kotlin/gokotlin/backend/IrToGo.kt) 标记挂起调用及上下文实参。只有可能挂起的调用才能取得当前帧。
2. [StateMachines](../compiler/kgo/src/main/kotlin/kgo/StateMachines.kt) 在内联之后、编码之前拆分表达式、分支、循环、挂起调用和异常区域。状态由整数标签和有类型的 Go 闭包表示，闭包保存后续状态要用的变量。
3. [Frame](../rt/frame.go) 的 `drive` 循环推进当前状态。调用挂起函数时建立子帧，子帧结束后把结果或异常交还父帧。遇到一个尚未就绪的操作，执行器交回工作线程。延时器、通道或完成回调保存等待对象。
4. 回调先取得唯一交付权，退出内部临界区后解绑其余等待，再发布恢复工作。若回调在注册返回前同步成功，可以直接继续执行。可取消操作会在真正交付结果时再检查一次取消。
5. `finally` 在自己的清理帧执行，允许再次挂起。清理帧抛出的新异常按 Kotlin 的控制流覆盖待传播结果。普通 `finally` 和并发子任务的异常聚合有不同规则。

编译结果是 MixGo 的中立 AST 单元。宿主提供函数、控制流和类型声明等 Go 能力，识别挂起点、拆分状态、调度和取消都在 Kotlin/Go 侧实现。

### 参数求值与挂起

对于 `receiver().use(argument())`，如果 `argument()` 是挂起函数，Kotlin 先调用 `receiver()`，再求实参。即使实参改变了外部变量，恢复后仍要调用先前取得的对象。`array()[index()] = load()` 的数组和下标同样先求值。编译器在[表达式转换](../compiler/backend/src/main/kotlin/gokotlin/backend/lower/ExpressionToStatementLowering.kt)时保存这些中间结果，再由状态机携带它们跨越挂起点。对照测试覆盖[调用与函数值](tests/compat/suspendorder/Main.kt)、[下标和属性写入](tests/compat/suspendwrites/Main.kt)与[异常、条件和具名参数](tests/compat/suspendexpressions/Main.kt)。

### 长函数与局部变量

连续的挂起调用会产生很多恢复位置。为了让 AST 深度不随每个调用线性增加，[状态机分段](../compiler/kgo/src/main/kotlin/kgo/StateSections.kt)会把长函数中的后半段放到独立的续体中。跨段局部变量共享带类型的存储，初始化和赋值仍在原有顺序执行。切到下一段继续使用当前帧，无需向调度器重新派发。MixGo 的 AST 深度限制保持不变。

`./kgo conformance --generated --race --vet suspend-statements` 会用同一份源码测试连续挂起、被闭包捕获的局部变量、循环与异常清理。`./kgo conformance --race --vet threadinheritance` 单独验证上下文元素跨继承层次调用覆写方法的行为。

## 调度和任务树

| 场景 | 执行约定 | 代码 |
| --- | --- | --- |
| `runBlocking` | 默认在调用者上驱动事件循环。挂起函数里直接嵌套的 `runBlocking` 可复用该事件循环 | [tasks.go](../rt/tasks.go) |
| `launch` 和 `async` | 注册到父任务后启动。支持 DEFAULT、LAZY、ATOMIC、UNDISPATCHED。惰性任务可被 start、join 或 await 启动 | [start.go](../rt/start.go) |
| `coroutineScope` | 等待主体和所有子任务。普通子任务失败会取消兄弟，清理完成后向调用者抛出。后续失败保存在 suppressedExceptions | [tasks.go](../rt/tasks.go) |
| `supervisorScope` | 隔离直接子任务的失败。失败的 async 在 await 时抛出，失败的 launch 交给上下文异常处理器 | [coroutine_context.go](../rt/coroutine_context.go) |
| `withContext` | 组合上下文，同一调度器继续当前执行，切换调度器时把结果调度回来。NonCancellable 可用于取消后的清理 | [delay.go](../rt/delay.go) |
| 默认调度器 | Default 和 IO 分别使用有并行度上限的工作队列。limitedParallelism 通过原调度器执行，帧挂起后释放并行额度 | [dispatcher.go](../rt/dispatcher.go) · [user_dispatcher.go](../rt/user_dispatcher.go) |
| 续体 | 支持 startCoroutine、createCoroutine、未拦截入口、自定义拦截器、可取消续体和分阶段恢复令牌 | [continuation.go](../rt/continuation.go) · [interceptor.go](../rt/interceptor.go) · [resume_token.go](../rt/resume_token.go) |

`CoroutineContext` 的元素按键查找。覆盖同一个键时使用右侧元素，折叠时把续体拦截器放在最后。任务上下文中的 Job 与父任务枚举、async 返回的 Deferred 保持同一对象身份。用户可实现上下文元素、调度器和续体拦截器。编译器为拦截器生成一个使用 `Continuation<Any?>` 的 Go 接口入口，供不支持泛型方法的 SDK 调用。

### 取消与恢复的先后顺序

同一挂起点只允许一个参与者取得恢复权。队列在锁内完成保留，离开锁后调用清理函数和用户回调。已排队的正常结果在交付前仍可能因父任务取消而失效。等待的子任务本身引起父任务失败时，`await` 需要把该子任务的异常交回调用者。相关路径见[帧的等待协议](../rt/frame.go)和[对照程序](tests/compat/awaitfailure/Main.kt)。

[任务监听器](../rt/job_observer.go)支持进入取消阶段和真正结束两个时机。取消登记、正常结束和移除监听器可以并发发生。手动任务在处理完其他监听器后汇总并交付回调异常。`CancellableContinuation.cancel(null)` 对事先登记的监听器保留原来的空原因，挂起方和事后登记的监听器收到构造出的取消异常。

[自定义协程](../rt/abstract_coroutine.go)把 `Job`、`Continuation<T>` 和 `CoroutineScope` 绑定到同一个实例。`resumeWith` 完成本体后仍然会等待子任务。`AbstractCoroutine` 和 `Delay` 在参考库中带有内部 API 标记，使用时应显式选择加入。参见[自定义生命周期](tests/compat/customcoroutine/Main.kt)和[调度时钟](tests/compat/dispatcherclock/Main.kt)。

## 原生事件循环与固定线程

[Dispatchers.Main](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines/-dispatchers/-main.html) 由应用宿主提供。命令行程序没有默认的 UI 线程，未安装主循环时向 Main 派发会得到 `IllegalStateException`。需要主线程的 Go 应用可以实现 [MainEventLoop](../rt/main_dispatcher.go)，在创建 `MainScope()` 或读取 `Dispatchers.Main` 前注册。

```go
handle := rt.InstallMainDispatcher(ui)
defer handle.Dispose()
```

- `Post(func())` 需要能从任意工作线程安全投递，包括从主循环自己投递，避免在队列已满时阻塞主循环。
- `IsCurrent()` 只在确定调用者正处于该线程时返回真。[Main.immediate](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines/-main-coroutine-dispatcher/immediate.html) 这时可原地继续。缺少线程判断的宿主可始终返回假。
- 注销只影响后续的调度器查找。已有作用域仍持有原调度器，应用应等这些任务和清理动作结束后再关闭事件循环。

[主循环示例](../examples/mainloop) 把 Go 的事件循环固定在一个原生线程上，另一个 goroutine 调用 Kotlin 的 `render` 并等待最终结果。Kotlin 切到 Default 做计算，再回到 Main 挂起和恢复。程序应打印 `rendered KOTLIN/GO`。该示例的队列只用于说明接入协议，窗口系统和事件源由应用选择。

显式的 `newSingleThreadContext` 和 [newFixedThreadPoolContext](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines/new-fixed-thread-pool-context.html) 使用[绑定原生线程的工作池](../rt/thread_pool.go)，使用者应在结束时关闭。任务挂起会交还执行位置。向已关闭的池派发会取消对应 Job，安排后续清理在 IO 上执行。自定义调度器拒绝提交时，运行时会结束相应等待，并保证回调与拒绝信号只有一个能交付结果。

## 协程上下文的安装与恢复

[ThreadContextElement](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines/-thread-context-element/) 可在恢复执行前安装状态，并在离开执行段时恢复。编译器为每个实现生成[类型转换方法](../compiler/backend/src/main/kotlin/gokotlin/backend/codegen/ThreadContextMethods.kt)，[调度器](../rt/thread_context.go)为每次恢复单独保存旧值。多个元素按上下文顺序安装，按相反顺序还原。同步完成的挂起调用可以继续使用已安装的状态。

[CopyableThreadContextElement](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines/-copyable-thread-context-element/) 的 `copyForChild` 在创建子任务时执行。附加上下文带有同键的覆盖元素时会调用 `mergeForChild`。`withContext` 可复用已有状态。跨调度器的更新和恢复可能重叠，实现者需要保证回调线程安全。Go 调度器不会为每个 Kotlin 任务固定一个原生线程，不能依赖 JVM 的 `ThreadLocal`。参见[复制用例](tests/compat/copycontext/Main.kt)、[取消与嵌套恢复](tests/compat/threadcontext/Main.kt)、[并发回调](tests/compat/threadworkers/Main.kt)和[运行时竞态测试](../rt/thread_context_test.go)。

## 通道、选择与流

- [CoroutineChannel](../rt/coroutine_channel.go) 使用 FIFO 等待队列。无缓冲、固定容量、自动扩容、合并和丢弃策略共用挂起协议。close 保留已经接受的元素，cancel 丢弃未消费元素并取消等待。
- [通道的类型投影](../rt/channel_views.go)共用原来的队列。把 `ReceiveChannel<Int>` 当作 `ReceiveChannel<Any?>` 使用不会创建转发协程。`produce` 的通道、生产者作用域和任务保留相同身份。自定义通道可以使用 [Kotlin 接口委托](tests/compat/channeldelegates/Main.kt)。
- [未交付处理](../rt/channel_loss.go)在关闭、丢弃和交付前取消时区分同步调用者与异步恢复方。回调异常保留原始原因。取消导致多个元素未交付时，其余回调仍会运行。
- [广播通道](../rt/broadcast.go)为每个订阅者维护队列。慢订阅者可以阻塞发送，取消订阅时会释放积压的发送。该 API 用来兼容旧代码，新代码可使用 `SharedFlow` 和 `StateFlow`。
- [select](../rt/select.go) 的所有候选共享同一续体。普通 select 按注册顺序尝试，selectUnbiased 打乱顺序。两个选择操作在无缓冲通道相遇时，[配对逻辑](../rt/select_channel.go) 按固定顺序锁定两个等待者，双方都能成功才转移元素。
- [Flow](../stdlib/src/kotlinx/coroutines/flow) 是由挂起回调组成的冷流。flow 检查上下文和异常透明度。channelFlow、callbackFlow、buffer 与 flowOn 用任务和通道隔开生产与消费。callbackFlow 返回前需要 close 或 awaitClose。
- [多路合并](../rt/flow_combine.go) 在同一结构化作用域中收集输入。每路都出现首个值后，combine 和 combineTransform 才使用最新值。传入用户回调的数组是独立快照。[对照程序](tests/compat/flowcombine/Main.kt) 也检查了 70 路输入和提前结束时的清理。
- [热流](../rt/shared_flow.go) 实现状态、重放、订阅和背压。onSubscription 在注册完成后、回放前执行。stateIn 和 shareIn 支持立即启动、首次订阅启动、WhileSubscribed 及自定义 SharingStarted 的命令流。
- [计时操作](../rt/flow_timer.go) 用可取消的等待实现 debounce、sample 和 timeout。Mutex 和 Semaphore 的等待者同样是续体。

## 跨类型转换与取消

[FlowRef](../rt/flow_reference.go) 和 [CollectorRef](../rt/collector_reference.go) 表示 Kotlin 代码中的流和收集器。普通参数传递保留具体对象和类型，在调用原生操作符时再取得挂起回调。`asStateFlow()` 和 `asSharedFlow()` 创建共享同一数据源的只读视图，运行时类型检查不会把它们还原为可写对象。[收集器身份](tests/compat/collectoridentity/Main.kt)、[流的协变](tests/compat/flowidentity/Main.kt)和[状态的实时读取](tests/compat/hotvariance/Main.kt)都有对照用例。

[热流收集示例](tests/compat/sharedterminal/Main.kt)检查了无限期等待与取消。用收集器调用 `SharedFlow.collect`，或给 `toList`、`toSet` 传入目标集合时，Kotlin 结果类型为 `Nothing`。收集期间已经交付的元素保留在目标集合中。显式调用 `AbstractFlow.collectSafely` 会把传入的收集器直接交给实现，正常的 `collect` 入口仍会检查上下文和异常透明度。`CoroutineName` 支持解构和带默认参数的 `copy`。

[ChannelResult](../rt/channel_result.go) 区分成功收到空值、暂时无数据和已关闭。正常关闭后读取失败结果的 `getOrThrow()` 会抛出 `IllegalStateException`。如果关闭时提供了异常，会继续抛出该对象。直接调用 `receive()` 另有通道关闭的异常约定。

[可取消续体](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines/suspend-cancellable-coroutine.html)在恢复值真正交给调用者前仍会检查取消。运行时对[分阶段恢复](../rt/resume_token.go)和同调度器直接恢复保留单次交付权。测试覆盖[无额外派发的恢复](tests/compat/undispatchedresume/Main.kt)和[回调失败](tests/compat/completionfailure/Main.kt)。

## 续体视图与核心库版本

[可取消续体的类型转换](../rt/cancellable_view.go)保留同一份取消登记、等待状态和恢复令牌。通过不同类型的引用尝试恢复，只有一次交付能成功。`suspendCoroutine` 和 `suspendCancellableCoroutine` 为回调声明 `EXACTLY_ONCE` 契约，支持在登记回调中初始化外部 `val`。[取消测试](tests/compat-core/1.11.0/cancelregistration/Main.kt)比较了等待发送、接收和迭代器检查时的恢复顺序。

新建作用域只采用调用者提供的 Kotlin 上下文元素。传入的 Job 继续负责父子关系和取消传播。通过 `minusKey` 移除调度器后，在该作用域中新建的普通子任务会选择默认调度器，见[作用域测试](tests/compat/scopecontext/Main.kt)。[命名并行度视图](tests/compat-core/1.11.0/namedlimits/Main.kt)限制同时运行的代码段。挂起会让出执行位置，视图沿用[原调度器的时钟](tests/compat-core/1.11.0/limitedclock/Main.kt)。

[核心库 1.11.0](https://github.com/Kotlin/kotlinx.coroutines/releases/tag/1.11.0) 的部分新增用法在 Go 端已有实现。

- `CompletableDeferred.asDeferred()` 保留等待、状态读取与取消能力。`SharedFlow.asFlow()` 隐藏热流接口，仍从原始源订阅。`StateFlow.onSubscription` 保留对当前值的读取。见[只读视图测试](tests/compat-core/1.11.0/readviews/Main.kt)。
- `Flow.any`、`all`、`none` 遇到决定结果的元素时会提前停止。`chunked` 按实际输入增长缓冲区，只在正常结束时送出末尾的不满批次。`associate`、`groupBy` 和带目标映射的重载支持可挂起的选择器。`ReceiveChannel.consumeTo` 直接写入调用者的集合。见[流与批处理测试](tests/compat-core/1.11.0/flowbatches/Main.kt)和[操作符源码](../stdlib/src/kotlinx/coroutines/flow/Terminals.kt)。

### 流提前返回时的取消

查到第一个匹配项时，收集器会用本次遍历独有的对象结束上游。上游的 `finally` 可能再次挂起。即使清理代码捕获了取消异常，`first`、`firstOrNull`、`singleOrNull`、`any` 等操作在接收自己的提前结束信号时也会重新检查任务是否仍然活动。清理代码抛出的其他异常按原样传播。`take` 有单独的结束规则。见[取消与提前返回对照](tests/compat-core/1.11.0/flowabort/Main.kt)和[运行时测试](../rt/flow_test.go)。

### 协程兼容设置

默认加载与 `kotlinx.coroutines` 1.11.0 对照的扩展函数。若项目依赖 1.8.0 的扩展解析，可以在构建时设置 `KGO_COROUTINES_API=1.8.0`。例如同一个 `StateFlow<Int>` 调用 `onSubscription` 时，1.8.0 使用 `SharedFlow` 的扩展，返回值不再公开 `value`。新版有更具体的重载，返回的只读状态视图可以继续读取 `value`。

```sh
KGO_COROUTINES_API=1.8.0 ./kgo -C examples/structured run .
KGO_COROUTINES_API=1.11.0 ./kgo -C examples/structured run .
```

该设置在 [FIR 解析之前](../compiler/frontend-bridge/src/main/kotlin/gokotlin/frontend/StdlibSources.kt)选择扩展声明，并参与 [K2 缓存键](planner/cache.go)的计算。旧扩展集不提供新增的 Flow 批处理、分组与聚合、`StateFlow.onSubscription`、`SharedFlow.asFlow`、`SharedFlow.collectLatest`、`CompletableDeferred.asDeferred` 和 `ReceiveChannel.consumeTo`。对于 `ChannelResult.getOrThrow()`，编译器也会选择该版本的错误提示。新版分别说明通道暂时没有结果和无原因关闭两种情况。两版都原样抛出用户提供的关闭原因。[空流的状态转换](tests/compat/emptysharing/Main.kt)也受该选项控制。对于没有初始值的 `stateIn(scope)`，1.11.0 在空流正常完成时抛出 `NoSuchElementException`，1.8.0 继续等待，调用方可以取消这次等待。该选项用于兼容已实现的源代码差异，不切换调度器，也不下载或替换整个 kotlinx.coroutines 库。两个选择均使用同一个 Kotlin AmiGo 和同一套 MixGo 宿主。

`./kgo conformance` 会选择和对照 JAR 对应的扩展集，`./kgo upstream --coroutines` 按 `--core-version` 选择。报告中的 `coroutinesApi` 记录实际使用的值。见[同源码切换与缓存测试](tests/verify_coroutine_extensions.py)。

### 查看挂起与恢复

打开 Go 执行跟踪时，[运行时](../rt/coroutine_trace.go)把帧地址和恢复状态号写入 `kotlin.frame` 事件，低层构建器还可记录 `kotlin.continuation` 事件。帧地址只适用于同一次运行。静态 API 清单无法说明调度顺序，可在测试程序上直接采集这些事件。

```sh
GOTOOLCHAIN=local go -C rt test -run '^Test(StacklessCallChain|StructuredSuspension)$' -trace "$PWD/build/kotlin.trace" .
GOTOOLCHAIN=local go tool trace -d=parsed build/kotlin.trace | grep kotlin.frame
```

要检查真正编译出的 Kotlin 代码，可追踪[混编示例](tests/fixtures/continuations)。它先让 3,000 个子任务等待同一个信号，再让 25,000 层调用恢复。以下命令在临时模块调用 Kotlin 的 `main`，检查挂起和恢复是否按帧、状态号成对出现。只保留统计结果。

```sh
(
  . ./build/kgo/activate
  KGO_TEST_RACE=1 python3 -B toolchain/tests/verify_continuations.py --trace build/stdlib/frames.json
)
```

报告中的 `parked` 是等待同一信号的子任务数，`peakOutstanding` 包括同时挂起的父帧。`extraGoroutines` 记录测量点相对起始值的变化，不能用来推算一次运行里总共创建过多少 goroutine。`workerChanges` 统计恢复时所在的 goroutine 是否变化。

## 运行边界

每个挂起的 Kotlin 任务都可以释放执行它的 goroutine。普通 Go 函数、同步系统调用和忙循环仍可占用执行线程，取消是协作式的。需要主动检查 `ensureActive()` 或使用挂起点。Go 创建的 goroutine 也不会自动加入 Kotlin 的 Job 树。

`gokotlin.concurrent.group` 启动的工作由显式创建的 Go goroutine 执行。挂起函数中的组等待会登记一个续体，将事件循环留给生产者。组内首个失败取消共享的 Go 上下文，等待其余 goroutine 退出后再传播异常。`runSuspending(ctx)` 可以把该上下文传给 Kotlin 挂起代码。[混合等待测试](tests/fixtures/groupbridge/Main.kt) 覆盖同一事件循环上的通道生产者、两个 Go 消费者和组失败时的清理。

直接从 Go 调用挂起函数时，首个参数是 `context.Context`，调用在 Go 边界等待最终结果。希望以 Go 错误处理异常时使用 `@Throws`。Kotlin 内部使用同一函数的状态机路径。为上游 Go 调用者保留的旧 `rt.RunBlocking` 接口和 Kotlin 编译产物使用的 `RunBlockingCPS` 有不同执行约定。

原生 Go 通道与可挂起 Kotlin 通道可通过显式适配互通。Go 侧无法无损表示无限容量、合并、丢弃和未交付回调。转换时会检查这些限制。已转换成原生 Go 通道的对象不能再参与 Kotlin select 的原子配对。原生通道阻塞等待可能使用辅助 goroutine。

平台 UI 事件需要宿主接入。JVM 线程局部存储、完整调试探针及部分 kotlinx.coroutines 扩展库尚未提供。Unconfined 在调用方立即启动，嵌套分发共用顺序队列，挂起后可由恢复方直接推进。不能依赖某个具体恢复线程。自定义调度器决定自身的排队策略。

### 流和计时器

[相邻流操作的合并](../rt/flow_fusion.go)保留上游上下文、缓冲容量及溢出策略。`transformWhile` 和 `flow` 检查收集与发送上下文，`flowOn` 在必要时切换调度器。`onCompletion` 的失败收集器会在订阅 `emitAll` 的输入之前重抛失败，避免读取一个永远不产生值的源。

`delay`、超时和 `select` 的定时分支可使用[调度器自己的时钟](../rt/delay_provider.go)。`sample` 使用有父任务的定时发送者。取消后会移除相应定时等待。阻塞的 Go 调用仍需应用显式响应上下文取消。

## 验证

```sh
KGO_TEST_RACE=1 ./kgo check
./kgo upstream --coroutines --fetch --list
./kgo upstream --coroutines --race --vet --report build/stdlib/coroutines.json
./kgo upstream --coroutines --core-version 1.11.0 --fetch --race --vet --cache-batches 8 --report build/stdlib/core-1.11.json
./kgo conformance --race --vet intercept interceptlow blockingnested dispatcher jobtree structured supervisor resumetoken
./kgo conformance --race --vet maindispatcher closedpool threadcontext copycontext undispatchedresume flowcombine
./kgo conformance --race --vet select selectloop channelmodes flowsafety flowtimer stateflow sharedflow sharing
GOTOOLCHAIN=local go -C rt test -race -count=3 .
```

[真实 Kotlin 压力程序](tests/fixtures/continuations/Main.kt) 先让 3,000 个 async 等待同一 Deferred，再统一恢复。另一次调用建立 25,000 层挂起函数链。它在等待期记录 goroutine 增量，允许少量运行时波动。[选择测试](../rt/select_test.go) 另测三候选选择的取消、两个选择互相收发和交付前取消。这里的规模是可重复的测试参数，不是固定容量上限。

[上游用例复跑说明](tests/upstream/README.md#kotlinxcoroutines-核心库)记录了参考依赖、虚拟时钟、语言版本、测试辅助代码和未执行用例。这里验证的是锁定版本的核心库行为。其他协程扩展、不同版本的内部二进制接口和全部平台调度器不在这组测试范围内。
