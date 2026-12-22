# 复跑 Kotlin 公共标准库测试

在源码仓库完成 `./kgo bootstrap` 后运行。参考端需要 Kotlin 2.5.0 编译器依赖和 JDK 25。Kotlin/Go 端使用当前激活的 AmiGo、MixGo 和源码树内的运行时。

```sh
./kgo upstream --fetch --list
./kgo upstream --race --vet coroutines ArraysTest
./kgo upstream --race --report build/upstream/results.json
```

`--fetch` 显式允许下载缺失的测试输入到 `build/upstream/2.5.0`。只下载 [Kotlin v2.5.0 的公共测试](https://github.com/JetBrains/kotlin/tree/v2.5.0/libraries/stdlib/test)、3 份 [JVM 平台声明](https://github.com/JetBrains/kotlin/tree/v2.5.0/libraries/stdlib/jvm/test) 和 [kotlin-test](https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-test/2.5.0/)。运行前校验 [源码清单](sources.sha256) 和 [依赖锁](../../jars25.json)。后续运行无需下载。完整的上游仓库或测试源码不会打进运行时。

也可以直接使用本地检出的 Kotlin v2.5.0 和本地测试包。保留上游 LF 换行，`--stdlib` 指向含有 `test` 和 `jvm/test` 的目录。

```sh
./kgo upstream --stdlib /path/to/kotlin/libraries/stdlib \
    --test-jar /path/to/kotlin-test-2.5.0.jar \
    --race --report build/upstream/selected.json collections/ArrayDequeTest time
```

`--jobs 1` 同时编译一组 Go 和 JVM，默认逐组执行。`--keep` 会输出并保留临时目录，内有源文件、生成入口、可执行文件和逐阶段日志。`--timeout` 是每阶段的秒数。`--vet` 会额外执行 `go vet ./...`。

## 用例范围

[索引器](TestIndex.kt) 解析 165 个公共 Kotlin 源文件，通过 PSI 识别 `@Test`、`@Ignore` 和文件内的继承关系。160 个文件有可运行用例，2,195 个直接声明的用例加上 567 个继承实例，合计 2,762 项。具体子类已覆盖的同名方法只执行一次。上游忽略的 `FloatMathTest.floatRangeConversion` 单列在报告中。这些数字指测试入口，不代表断言数量或者 API 覆盖率。

`test/js` 下的可移植集合测试使用上游 JVM 工厂声明。它们验证的是 Kotlin 集合行为。测试还涉及标准库内置的协程基础设施。`kotlinx.coroutines` 的结构化并发和调度器另有[跨目标测试](../../COROUTINES.md)。

[测试装配](program.py) 在临时副本中移除测试框架注解和相关导入，保留方法体、断言和行号。每个用例都新建测试类实例。共享的辅助声明从锁定的源文件提取，`TestPlatform.current` 选用 JVM 语义。字符串编码、正则标志取自上游 JVM 实现。参考端使用上游 `javaClass` 比较类型，Go 端使用 Kotlin `KClass`，两端都断言类型相等。`ArraysTest` 在 JVM 端使用 JDK 8 的编译 API，避免较新 JDK 为异构数组引入额外的交集上界，执行仍使用 JDK 25。

每个用例必须在两端各出现一次成功标记。缺少标记、重复标记、编译或执行失败、竞态报告和断言失败都会导致非零退出码。JSON 含测试来源、行号、继承来源、输入摘要和逐项结果。`passed` 记录两端都成功执行的断言用例数。`success` 还要求编译、执行和启用的 `go vet` 全部成功。单独的 vet 诊断会保留执行结果并使对应批次和总体验证失败。`./kgo upstream --list` 只做输入校验和索引，不计入行为验证。

## kotlinx.coroutines 核心库

[测试输入清单](coroutines.py)分别锁定两个版本的源代码提交、归档摘要、JVM 核心库和 AtomicFU。运行测试程序时只把选定的参考包加入类路径。运行 Kotlin 编译器的类路径和应用本身的依赖都保持不变。

| 对照版本 | 公共源码文件 | 含测试入口的文件 | 直接声明 | 继承实例 | 默认可执行入口 |
| --- | ---: | ---: | ---: | ---: | ---: |
| [1.8.0](https://github.com/Kotlin/kotlinx.coroutines/tree/1.8.0/kotlinx-coroutines-core/common/test) | 145 | 138 | 1,056 | 160 | 1,215 |
| [1.11.0](https://github.com/Kotlin/kotlinx.coroutines/tree/1.11.0/kotlinx-coroutines-core/common/test) | 153 | 146 | 1,139 | 160 | 1,298 |

每版还有一个上游忽略的入口。直接声明和继承实例之和包括 `CancellableContinuationHandlersTest.testSegmentAsHandler`。它直接访问 JVM 分段队列的私有取消接口。Go 等待队列没有这个内部类，测试装配时跳过这一条方法声明。`--list` 和 JSON 的 `excluded` 都列出原因，`--include-internal` 可以尝试编译这个实现专属用例。上表的默认入口数假设全部依赖已就绪。它们表示可运行的数量，通过数见每份报告的 `passed` 与 `success`。

### 使用已校验的缓存

默认为 1.8.0。显式使用 `--fetch` 时允许把缺失的测试输入下载到 `build/upstream`，会先检查 SHA-256 再使用。第一行仅验证输入和建立索引。第二行执行测试，第三行重复此过程验证另一个版本。

```sh
./kgo upstream --coroutines --fetch --list
./kgo upstream --coroutines --race --vet --jobs 2 --timeout 600 \
  --report build/upstream/core-1.8.0.json
./kgo upstream --coroutines --core-version 1.11.0 --fetch --race --vet --jobs 2 --timeout 600 \
  --report build/upstream/core-1.11.0.json
```

### 使用本地归档

```sh
./kgo upstream --coroutines --core-version 1.11.0 \
  --core-archive /path/to/1.11.0.zip \
  --test-jar /path/to/kotlin-test-2.5.0.jar \
  --core-jar /path/to/kotlinx-coroutines-core-jvm-1.11.0.jar \
  --atomicfu-jar /path/to/atomicfu-jvm-0.32.1.jar \
  --race --vet --report build/upstream/flow.json FlowOnTest JobTest
```

去掉最后两个文件名可运行全部可用的用例。对照 1.8.0 时可以直接使用引擎中的同版本核心库，AtomicFU 版本为 0.23.1。

执行期间，Go 端会选择与对照版本相应的[协程兼容设置](../../COROUTINES.md#协程兼容设置)。例如，两个版本对同一份 `StateFlow.onSubscription` 源码能解析出不同的返回类型。报告同时记录参考核心库及扩展集的版本。`./kgo conformance` 也会使用这一规则。两端比较同版本行为。

### 版本相关的用例

- `CombineParametersTest` 使用异构可变参数。1.8.0 的 21 个用例在 JVM 参考端使用 Kotlin 2.5.0 编译器的 2.2 语言模式。Go 端使用默认语言模式。1.11.0 的同组用例使用 2.5 语言模式。报告中的 `jvmLanguage` 会记录每批的参考语言模式。
- `ChannelUndeliveredElementTest` 的计数器依赖 [AtomicFU 0.23.1](https://repo.maven.apache.org/maven2/org/jetbrains/kotlinx/atomicfu-jvm/0.23.1/) 或 [0.32.1](https://repo.maven.apache.org/maven2/org/jetbrains/kotlinx/atomicfu-jvm/0.32.1/)。参考端使用该版本的 JVM 包。Go 端的[测试辅助代码](AtomicFixture.kt)使用 Kotlin 原子布尔值实现计数器的读写。应用程序不需要 AtomicFU。离线且没有提供相应的包时，两版均会把额外的 11 个用例列为未执行。
- 1.11.0 的虚拟时钟会检查事件循环的归属。Go 与 JVM 都使用各自的本地事件循环，测试辅助代码中 `usesSharedEventLoop` 为假。
- [独立程序](../compat-core/1.11.0)补测上下文、计时、取消时序、只读视图、命名调度器、批处理与分组。使用 `./kgo conformance --core-jar /path/to/kotlinx-coroutines-core-jvm-1.11.0.jar --race --vet readviews namedlimits limitedclock flowbatches` 可单独运行。程序需要使用此版本对应的核心库。报告保留 JAR 名称和摘要。

两端使用同一份 [TestBase](CoroutineTestBase.kt) 记录 `expect` 和 `finish` 的执行顺序、预期异常及未捕获异常。索引器移除测试框架注解，保留测试方法、断言和辅助函数。遇到跨文件继承时会带上声明文件。参考端通过 `-Xfriend-paths` 访问锁定版本的内部声明。虚拟时钟测试使用归档中的 `VirtualTime.kt` 和被测调度器的实际定时接口。旧版选择入口复用相同的选择协议。上游的通道结构检查在 Go 端会检查本机环形缓冲区、发送与接收队列和挂起帧的一致性。压力倍率为 1，不包括上游专门的压力、平台集成和线性一致性套件。

上游代码的许可见 [1.8.0](https://github.com/Kotlin/kotlinx.coroutines/blob/1.8.0/LICENSE.txt) 与 [1.11.0](https://github.com/Kotlin/kotlinx.coroutines/blob/1.11.0/LICENSE.txt)。测试归档和提取的上游源码仅作为本地测试输入，未随本项目的源码或工具包发布。
