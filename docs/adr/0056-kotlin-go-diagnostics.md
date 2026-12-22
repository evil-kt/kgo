# 0056 · Kotlin/Go 的异常诊断与十项平台差异

## 状态

已采纳。2026-12-20，Kotlin AmiGo 0.2.1。适用于 `./kgo` 的混编路径。独立的 MixGo 宿主和 AST 协议保持不变。

## 为什么单独记录这十项

上一轮把 368 个历史程序中的 316 个分别交给 Kotlin/JVM 和 Kotlin/Go。10 个依赖 Go 专有包，42 个没有通过 JVM 参考编译。在可比较的程序里，306 个标准输出逐字相同，其余 10 个都在输出比较阶段出现差异。原脚本会把文件改名为 `Main.kt`，并在入口外加一层 `legacyEntry`，这会影响检查文件名或栈帧的程序。

本次保留原文件名和入口，另用 Kotlin/JS 交叉核对。**修复三项，七项无需处理。** 一项标为“已修复”，意味着已消除该项中丢失 Kotlin 信息或出现多余栈帧的问题。三端仍可以有各自的异常文本和内部栈帧。“无需处理”只接受下表写明的行为，仍会执行回归检查。上游 `.go` 快照没有 Kotlin 源符号表，按旧入口验证。下表对应的是从原始 `.kt` 文件重新构建的程序。

## 逐项决策

默认对照版本为 Kotlin 2.5.0。表内的异常名省略了不影响讨论的包名。JS 使用 IR、ES 模块和 Node.js，堆栈启用 source map。每行链接到原始输入。

| 样例 | 结论 | Kotlin/Go | Kotlin/JVM | Kotlin/JS | 取舍 |
| --- | --- | --- | --- | --- | --- |
| [cast_inline](../../tests/golden/cast_inline/cast_inline.kt) | 已修复 | `Other` 和 `kotlin.String` 转 `Text` 失败时报告 Kotlin 类型名 | 描述 Java 类、模块与类加载器 | 此例的异常消息打印为 `undefined` | 使用源码类型名，保留失败类型和目标类型。无需伪造 Java 模块 |
| [exception_subclass_trace](../../tests/golden/exception_subclass_trace/exception_subclass_trace.kt) | 已修复 | 栈顶为 `main.fail`，抛出行 8、9，调用行 24、29 | `Exception_subclass_traceKt.fail`，行号相同 | 先见 `captureStack` 与构造器，再见 `fail` | 以 Kotlin 调用点为准，隐藏构造器和编译产生的重复帧 |
| [panic_trace_order](../../tests/golden/panic_trace_order/panic_trace_order.kt) | 已修复 | `pick:4`、`helper:8`、`divide:13`，调用行分别为 26、32、38 | 越界还有一层 Java 集合调用，异常为 `ArrayIndexOutOfBoundsException` | 越界是 `IndexOutOfBoundsException`，有 JS 运行时帧，本例整数除零得到 0 | 修复 `Boom` 重复栈帧。保留 Go 越界的公共异常类型及除零的 `ArithmeticException` |
| [exception_super_expression](../../tests/golden/exception_super_expression/exception_super_expression.kt) | 无需处理 | `Exception: root` | `java.lang.Exception: root` | `Exception: root` | 原因构造器沿用本平台异常文本，父类和子类的求值顺序保持一致 |
| [exceptions_basic](../../tests/golden/exceptions_basic/exceptions_basic.kt) | 无需处理 | `IllegalStateException: x` | `java.lang.IllegalStateException: x` | 与 Go 相同 | 只保留平台类名拼写的差异，检查消息、原因、捕获和继承 |
| [exceptions_more](../../tests/golden/exceptions_more/exceptions_more.kt) | 无需处理 | `Exception: IllegalStateException: inner` | 内外两层都有 `java.lang.` | 与 Go 相同 | 嵌套原因遵循同一套简名规则，不改用户提供的消息 |
| [try_catch](../../tests/golden/try_catch/try_catch.kt) | 无需处理 | 末行 `Throwable: plain` | 末行 `java.lang.Throwable: plain` | 与 Go 相同 | 其余 50 行一致，包括匹配、返回、跳转及 finally 顺序 |
| [collection_aliases](../../tests/golden/collection_aliases/collection_aliases.kt) | 无需处理 | 本次 `{b=2, a=1}` | 本次 `{a=1, b=2}` | 本次 `{b=2, a=1}` | HashMap 不承诺顺序。只允许这一行的两项换位，键、值和其他行均校验 |
| [toplevel_props](../../tests/golden/toplevel_props/toplevel_props.kt) | 无需处理 | `derived == 6` | `derived == 1` | `derived == 0` | 保留 Go 顶层依赖初始化。类成员仍遵守 Kotlin 的声明顺序 |
| [when_exhaustive_smartcast](../../tests/golden/when_exhaustive_smartcast/when_exhaustive_smartcast.kt) | 无需处理 | 两次都捕获 `NoWhenBranchMatchedException` | 首次兜底时产生 `NullPointerException` | 首次兜底时产生原生 `TypeError` | 仅涉及未检查转换破坏非空约束的输入。保留明确的分支匹配失败异常 |

## 决策链

本记录更新 [ADR 0005](https://github.com/CaspianVahagn/gokotlin/blob/a46fe607bed82678004a56287036fe12f9c26b4d/docs/adr/0005-casts.md) 中关于转换错误源类型拼写的部分。沿用 [ADR 0006](https://github.com/CaspianVahagn/gokotlin/blob/a46fe607bed82678004a56287036fe12f9c26b4d/docs/adr/0006-exception-hierarchy.md) 的异常层次和 [ADR 0008](https://github.com/CaspianVahagn/gokotlin/blob/a46fe607bed82678004a56287036fe12f9c26b4d/docs/adr/0008-try-catch-closure.md) 的捕获机制。升级时，Kotlin AmiGo 驱动与 `rt` 需要成套更新，显式 `replace` 的项目也应同步切换。

### 1. 区分源码诊断和平台呈现

[Java Throwable](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/lang/Throwable.html#toString()) 的字符串包含运行时类名。普通异常的四个样例里，JS 和 Go 的全部输出相同。为 Go 加上 `java.lang.` 会混淆异常的来源。保留简名，同时要求 `message`、`cause`、`catch` 和 `finally` 的行为稳定。测试只对 JVM 已知的具体行设置另一份期望值。

转换失败曾输出 `*main.Other`、`string`。这些名称暴露了 Go 的承载类型，重命名 Go 导出符号还可能改变错误消息。现在[失败路径](../../rt/cast.go)复用[类型令牌](../../rt/class_token.go)的名称，数字类型使用同一路径。用户类能保留 Kotlin 包名，原生 Go 值缺少 Kotlin 分类器时保留其 Go 类型。错误消息不调用用户的 `toString()`。`as?` 的失败返回值保持为 null。直接将 null 强转为非空类型，用这两个版本的 K2 编译时，Go 与 JVM 均为 `NullPointerException`，JS 2.4.21 为 `ClassCastException`，JS 2.5.0 为 `NullPointerException`。

### 2. 以调用点为准，保护真实递归

旧版把导出名 `Fail` 当成源函数名，还把 `try` 生成的闭包和外层函数都显示为 `main`。直接抛出 `Boom` 时，第 32 行是调用点，第 31 行只是进入 try。过去仅对部分 panic 启用合并，因此表现不一致。

1. [编译器](../../compiler/kgo/src/main/kotlin/kgo/TraceNames.kt)在特化和导出重命名前记录 Kotlin 声明，以源文件、行和列关联实际生成的符号。包含类成员、重载、显式属性访问器及 `@GoName`。导出的 Go 函数名称不变。
2. 编译器使用普通 Go 声明登记名称。文件名从运行时调用帧取得，名称表首次使用时才展开。零大小的元数据变量让跨文件的早期调用也能先取得源类型名，无需改变用户属性之间的依赖。
3. [运行时](../../rt/trace_names.go)先识别物理闭包与直接父帧、循环包的实现与转发入口，再恢复源码名。保留最内层调用行。编译器单独标记 `@Throws` 和数组边界生成的转发函数。相同名称、相同行号或同一个递归函数都不足以单独触发合并。显式声明的 `func143` 也优先于闭包命名规则。没有映射的原生符号保留原表示。
4. 交叉验证发现，合并循环包时，基类类型更名会改变 Go 匿名嵌入字段的名字。[Kotlin AmiGo 的包规划器](../../toolchain/planner/bind.go)用 Go 类型绑定同时更新该字段及引用，保留无关同名字段。[混编样例](../../toolchain/tests/fixtures/diagnostics/)覆盖了该情形、递归、同名文件、显式导出名、跨文件初始化和 `-trimpath`。

原始 `exception_subclass_trace` 硬编码了 `main.Fail (`。变更后，Go 与 JVM 对这条旧断言都打印 false，因此相同的布尔输出不能证明修复成功。`panic_trace_order` 的旧显示函数在没有路径斜杠的 JVM 栈上还会重复拼接函数名。两个样例都追加一次观察运行，只替换捕获后的打印逻辑，保留抛出点、调用点及行号。Go 的断言逐帧检查名称、位置和数量。

[List.get](https://kotlinlang.org/api/core/kotlin-stdlib/kotlin.collections/-list/get.html) 约定越界抛出 `IndexOutOfBoundsException`。Go 保留此公共类型，JVM 的具体子类型属于该层次。JS 在这个样例中将除法编译为 `a / b | 0`，除零得到 0。Go 的异常转换规则不随 JS 改变。

### 3. 对集合只接受未承诺的顺序差异

[HashMap 的遍历顺序](https://kotlinlang.org/api/core/kotlin-stdlib/kotlin.collections/-hash-map/)没有保证。为迁就 JVM 当前的表布局而重排输出，会引入额外行为。依赖顺序的调用方可以明确排序或选择 `LinkedHashMap`。验证仍对比排序后的键和所有值。

### 4. 遵守前端检查，保留 Go 顶层依赖初始化

`val derived = next()` 在前，`val base = 5` 在后，`next()` 返回 `base + 1`。同文件内直接写 `base + 1` 会被 K2 拒绝。[作用域](https://kotlinlang.org/spec/scopes-and-identifiers.html)允许声明引用后文的名字，[确定初始化检查](https://kotlinlang.org/spec/declarations.html#property-initialization)需要结合[过程内分析](https://kotlinlang.org/spec/control--and-data-flow-analysis.html)理解。不能将[类和对象的初始化顺序](https://kotlinlang.org/spec/declarations.html#classifier-initialization)直接套到文件顶层。

间接读取在本例中能通过前端。JVM 先调用 `next()`，读到静态字段的零值。JS 的[顶层延迟初始化](https://kotlinlang.org/docs/js-ir-compiler.html#lazy-initialization-of-top-level-properties)发生重入，读到 `undefined`，与 1 相加得到 `NaN`，转换为 Int 后是 0。将 `base` 声明移到前面或另一个文件，三个目标在实测中都得到 6。

决定保留 [Go 包初始化](https://go.dev/ref/spec#Package_initialization)对函数体引用的传递依赖分析。允许能被降成无环物理包图的 Kotlin 引用环。真正的初始化依赖环和纯 Go 导入环仍会报错。

### 5. 不复制错误消息构造期间的二次失败

样例用[未检查的泛型转换](https://kotlinlang.org/docs/generics.html#unchecked-casts)把 `Holder<Shape?>` 当作 `Holder<Shape>`。实际值为 null，穷尽式 when 没有任何匹配项。

- 2.4.21 下三个目标都抛出 `NoWhenBranchMatchedException`。JS 的空消息在原样例里显示为 `undefined`，Go 和 JVM 为 `null`。
- 2.5.0 的 JVM 辅助函数先检查非空参数，JS 辅助函数先读取类型信息来构造消息，分别触发空指针异常和原生类型错误。原始程序在第一处就终止了。独立捕获表达式和语句两处异常，结果相同。
- Go 保持原有的兜底异常和空消息。若未来补充 subject 信息，必须先处理 null，确保异常类型和捕获路径不变。此决定不放宽正常空安全检查。

## 如何复验

在已完成 `./kgo bootstrap` 的源码目录运行。`--list` 只展示[决策清单](../../toolchain/tests/diagnostics/decisions.json)。省略参考端参数时仅验证 Go。三端对照还需 Node.js 和与当前引擎版本匹配的 Kotlin/JS 标准库 KLIB。脚本核对 KLIB 的 SHA-256，不自动下载依赖。

```sh
./kgo diagnostics --list
./kgo diagnostics --race --vet --report build/decisions-go.json
./kgo diagnostics --race --vet --jobs 2 \
  --js-stdlib /path/to/kotlin-stdlib-js-2.5.0.klib --report build/decisions-25.json
KGO_USE_ENGINE=2.4.21 ./kgo diagnostics --race --vet --jobs 2 \
  --js-stdlib /path/to/kotlin-stdlib-js-2.4.21.klib --report build/decisions-24.json
```

[执行器](../../toolchain/tests/diagnostics/run.py)分别记录标准输出摘要、退出码、原始程序和栈观察程序的结果。[校验规则](../../toolchain/tests/diagnostics/expect.py)要求所有选定目标符合该版本的预期。`sameStdout` 只表示原始标准输出字节是否相同，`verified` 表示该决策规定的行为是否得到验证。已接受项不跳过编译、执行或断言。对照版本变更、出现新增差异或异常类型及控制流变化时，重新审查对应决策。
