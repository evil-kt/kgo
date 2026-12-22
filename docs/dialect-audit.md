# 从 gokotlin 方言迁移到 Kotlin/Go

kgo 只编译一种 Kotlin 语义。旧的 `gokt` 驱动、64 位 `Int` 常量重写器、两套集合表示之间的模式选择，以及打包时的标准库覆盖层都已撤下。旧规则可在 [gokotlin 0.12.0-alpha 的 D1–D22](https://github.com/CaspianVahagn/gokotlin/blob/a46fe607bed82678004a56287036fe12f9c26b4d/docs/dialect.md) 中查阅。需要复现历史结果时按[维护说明](maintenance.md)检出上游标签。

## 现有项目要改什么

| 旧用法 | 当前行为或迁移方式 |
| --- | --- |
| 用 `Int` 或 `UInt` 存放 64 位数 | 改用 `Long` 或 `ULong`。Kotlin 的 `Int` 和 `UInt` 在 64 位主机上也只有 32 位 |
| 在 Kotlin 中直接消费超出范围的 Go `int`、`uint` | 标量转换失败时抛出 `ArithmeticException`。需要保留完整机器字时，在 Go 边界显式返回 `int64` 或 `uint64` |
| 把任意 Go `rune` 读为 Kotlin `Char` | 超出 `0..65535` 时抛出 `IllegalArgumentException`。需要完整码点时用 `Int`，例如由 Go 返回 `int(r)` |
| 无导入地使用 `runes()`、`runeCount()`、`bytes()`、`unsafeBytes()`、`ByteBuilder` | 从 `kotlin.go` 显式导入。`runes()` 返回 `List<Int>`。`unsafeBytes()` 提供只读用途的共享视图，需要写入时用 `encodeToByteArray()` |
| `@file:GoBuild`、`@GoEmbed` 和 `embedded()` | 已移除。混编入口原本也无法生成这些指令。请在 Go 文件中使用 `//go:build` 或 `//go:embed`，将所需声明提供给 Kotlin |
| `@GoName`、`@GoEmbedded`、`@GoTag`、`@GoBlankImport`、`GoSlice`、`Ptr`、`Chan` 和 `gokotlin.*` 扩展 | 继续使用。它们面向 Go 互操作，独立于旧编译模式 |

```kotlin
import kotlin.go.bytes
import kotlin.go.runeCount
import kotlin.go.runes

fun main() {
    val s = "😀"
    check(s.length == 2)
    check(s[0].code == 55357 && s[1].code == 56832)
    check(s.runeCount() == 1 && s.runes().single() == 128512)
    check(s.bytes().size == 4)
}
```

### 数字转换

K2 负责源码常量求值。[基础运算](../compiler/backend/src/main/kotlin/gokotlin/backend/codegen/KotlinGoPrimitives.kt)按 Kotlin 位宽执行，`1 shl 64` 得到 `1`。后端只在 Go 常量会越界时单独处理 `Long` 和 `ULong`，不再把未求值的 `Int` 子表达式扩大到 64 位。保留字面量的原始写法之前会核对 K2 已算出的值。

[rt.NumberToInt](../rt/number.go) 和 [rt.DoubleToInt](../rt/numeric.go) 是唯一转换实现。[kgoabi](../rt/kgoabi/number.go) 保留已生成代码使用的入口。`val n: Number = 1e10` 的 `toInt()` 饱和为 `2147483647`，`toByte()` 与 `toShort()` 都得到 `-1`，`toLong()` 保留 `10000000000`。自定义 `Number` 的各个转换仍调用对应的覆盖方法。

### Go 边界

原来 Go 返回 `4294967303` 后，Kotlin 直接打印得到 `4294967303`，加零却得到 `7`。[标量检查](../rt/go_scalars.go)保留原始 Go 签名，并在值进入 Kotlin 时检查范围。[Go 调用](../compiler/backend/src/main/kotlin/gokotlin/backend/codegen/GoCalls.kt)处理返回值、属性和多结果。解构会在同一次 Go 调用的错误检查之后校验具名分量。导出函数及回调也会检查标量形参。

[切片](../compiler/backend/src/main/kotlin/gokotlin/backend/codegen/GoSlices.kt)在取值时检查，转为 `List` 后仍读取共享数据。`[]int32` 和 `[]rune` 可有相同 Go 存储，但 `GoInt32` 不受 `Char` 的上限约束。验证见[混编样例](../toolchain/tests/fixtures/scalars/Main.kt)和[运行时测试](../rt/go_scalars_test.go)。检查范围由声明的 Kotlin 类型决定，原生 Go 内存中的值不会被预先扫描或改写。原生指针、擦除类型及容器的其他限制见[投影说明](../toolchain/PROJECTION.md)。

### 文本和排序

原来 `"😀"` 和 `"\uE000"` 先调用 `compareTo` 再比较结果会得到 `-1987 < 0`，直接写 `a < b` 或 `a.compareTo(b) < 0` 时却降成了 Go 字节比较。UTF-16 的首个单元是 `0xD83D` 和 `0xE000`，UTF-8 的首字节是 `0xF0` 和 `0xEE`，排序方向相反。

现在两种写法都调用 [rt.CompareStrings](../rt/compare.go)。[排序回归](../toolchain/tests/compat/stringorder/Main.kt)还检查 `minOrNull()`、`maxOrNull()` 与 `sorted()` 的一致性。历史 Go 代码使用的 `CharAt`、`IndexFrom`、`HasPrefixFrom`、`PadStart`、`PadEnd` 和 `SetLength` 也复用 [UTF-16 实现](../rt/strutil/utf16.go)。

## 编译器维护边界

| 上游规则 | 目前的实现 |
| --- | --- |
| D1、D3、D6、D7 | 按上述数字和文本规则执行。Go 的 `int`、`uint`、`rune` 和 `string` 继续作为存储与调用约定 |
| D13–D15 | 普通 Kotlin 集合使用引用对象和 Kotlin 键相等性。已删除私有列表降为裸切片的优化、逐类型生成数据类键结构和 Go `comparable` 限制。原生 Go 切片与映射有独立投影 |
| D18 | [StateMachines](../compiler/kgo/src/main/kotlin/kgo/StateMachines.kt) 和 [task](../rt/tasks.go) 负责挂起和结构化并发。Kotlin 内部保留元组对象，Go 入口可拆分结果。普通 Go 上下文的阻塞调用和原生通道仍支持已有 Go 调用者 |
| D19 | 统一使用 [KClass、类型令牌](../compiler/backend/src/main/kotlin/gokotlin/backend/codegen/ReflectionTokens.kt)和属性引用。完整成员枚举仍在 [KModuleMetadata 设计](design/kmodule-metadata/README.md)范围内 |
| D20–D22 | 保留 Kotlin 相等、哈希、数组和元组身份，以及 [Go 名称映射](../compiler/backend/src/main/kotlin/gokotlin/backend/codegen/GoNames.kt)。Kotlin 调用者依据 Kotlin 模块头解析名称，Go 入口可调整大小写 |
| D2、D4、D5、D8–D12、D16、D17 | 保留原生标量、`any`、空值装箱、类指针和 `panic/recover`。异常展示、顶层初始化、非法空值和 `HashMap` 遍历顺序仍按 [ADR 0056](adr/0056-kotlin-go-diagnostics.md)执行 |

[构建入口](../toolchain/compiler.py)只打包 `frontend-bridge`、`goast`、`backend` 和 `kgo`。规划器调用 [JointKt](../toolchain/planner/cache.go)、[ImportFactsKt](../toolchain/planner/references.go) 和 [ProjectionKt](../toolchain/planner/projection.go)。[Wire](../compiler/kgo/src/main/kotlin/kgo/Wire.kt) 编码 AST。调试和历史测试仍可用 `KGO_DUMP_AST=1` 打印 Go 代码。编译器内部的 `gokotlin.*` 包名、JAR 名称和资源路径继续保留。

[标准库](../stdlib/src)和[平台扩展](../stdlib/ext)各自只有一份源码。修改生成文件时同步更新 [生成器](../stdlib/generate)，然后运行 `python3 -B stdlib/generate.py --check --unicode`。协程 API 版本选择继续用于验证不同版本的 `kotlinx.coroutines`。

## 快照和复验

[快照验证器](../toolchain/tests/verify_golden.py)已接入 `./kgo check`。每个样例在独立模块中只编译 `.kt`，随后单独运行对应 `.go`，两份输出都必须逐字节匹配 `.out`。其他上游快照仍作为历史输入保留。

| 用例 | 检查内容 |
| --- | --- |
| `is_number_type` | 装箱数值、动态类型和窄化转换 |
| `int64_semantics`、`int_consts`、`int_overflow`、`const_source_form`、`primitives` | 32 位 Int、64 位 Long、位移、回绕和常量表达式 |
| `unsigned_basics` | 32 位 UInt 与 64 位 ULong |
| `string_index_char`、`strings_utf8` | UTF-16 索引、显式码点视图和 UTF-8 字节视图 |

在已构建的源码目录中运行下列命令。更新基准时只传入已审查的用例名。更新器会先核对新生成的 Go 程序与 Kotlin 的输出。

```sh
( . build/kgo/activate && python3 -B toolchain/tests/verify_golden.py )
( . build/kgo/activate && python3 -B toolchain/tests/verify_golden.py --update int_consts )
./kgo conformance --vet --batch-size 4 foldedwidth numberboundaries stringorder customnumber
```
