# Go 类型在 Kotlin 中的用法

在 Kotlin 中导入 `go.<包路径>.<符号>`，不需要手写桩文件。编译器根据 Go 选出的
源文件读取 `go/packages` 和 `go/types` 的结果。标准库、第三方包和依赖图完整的
本地 Go 子包使用同一套声明生成器。下面的例子可以在 `examples/projection` 运行。

```kotlin
import go.github.com.google.uuid.UUID
import go.github.com.google.uuid.parse
import go.github.com.google.uuid.parseOrThrow
import go.github.com.google.uuid.parseResult

fun decode(text: String): UUID = parseOrThrow(text)
fun valid(text: String) = parseResult(text).isSuccess

fun inspect(text: String) {
    val (id, error) = parse(text)
    println(id.string())
    if (error != null) println(error.message)
}
```

Go 一侧可以直接声明 `var id uuid.UUID = Decode(text)`。这里的 `UUID` 保留
`github.com/google/uuid.UUID` 及其 `[16]byte` 底层表示。赋值复制 16 个字节，
`==` 使用 Go 的数组比较。类型可比较性由 Go 类型检查器提供，私有字段也会影响结果。

## 跨包签名、接口和回调

Kotlin AmiGo 0.5.0 支持间接类型、结构化接口和具名函数的 lambda 转换。在激活后的终端
运行 `go -C examples/interop run .` 可看到 `Hello, Ada` 和 `KOTLIN`。
[示例 Go 包](../examples/interop/greeting/greeting.go)使用另一个包里的具名类型。

```go
type Labels = records.Labels
func Format[T any](who interface{ Display() string }, render records.Render[T]) (T, error) {
    return render(who.Display())
}
```

[同一份 Kotlin 程序](../examples/interop/Main.kt)只需要业务包的符号。

```kotlin
import go.interop.local.demo.greeting.formatOrThrow
import go.interop.local.demo.greeting.person
import go.interop.local.demo.greeting.words

class Guest(private val name: String) {
    fun display(): String = name
}

fun fromGo(name: String): String {
    val labels = words()
    return formatOrThrow<String>(person(name)) { value ->
        (labels["hello"] + ", " + value) to null
    }
}

fun fromKotlin(name: String): String =
    formatOrThrow<String>(Guest(name)) { it.uppercase() to null }
```

### 跨包类型

- 绑定器从显式请求的 Go 包出发，沿导出签名、字段、类型参数、别名及方法集收集所需的
  类型声明。每个包路径和声明名只展开一次，递归类型仍用名称引用。间接包的无关函数、
  变量、常量及其他类型不自动加入 Kotlin 作用域。需要调用其顶层函数时仍需正常导入。
- `type A = B` 保留别名和真实目标。`type A B` 保留独立身份和方法集。多层别名与泛型
  别名解析到具体 Go 存储类型。Gin 的 `html/template.FuncMap` 和 Protobuf 的
  `protoreflect.ProtoMessage` 不再要求额外添加一个只用于触发绑定的 import。
- `go kgobind -model` 将同一批次的共享声明放在按导入路径排序的首个根包的
  `native.dependencies` 中。客户端应一起读取所有根包和这些按需片段。`go kgobind`
  输出已经合并好的 Kotlin 签名，显式声明优先。有源码位置时保留 `// go-source`。

### 接口匹配

- Go 侧用 `go/types` 检查完整方法集。只有指针实现的接口不会加到值类型上。
  方法顺序、参数名和别名拼写不影响匹配。参数位置、返回值、具名类型身份和
  `...T` 与 `[]T` 的区别都会影响匹配。方法集相同的不同接口保持各自的声明身份，
  在调用点用具体类型重载处理赋值，避免生成循环继承。
- 具有完整、公开方法集的匿名接口在 `kotlin.go.interfaces` 中得到编译器生成的
  类型名，必要时按原方法集发射 Go `interface { ... }`。请用类型推断接收返回值，
  不要将生成的名字当成稳定公共 API。含未导出方法、开放类型参数或类型集约束的
  字面量不会退化为 `Any?`。Go 空接口仍对应 `Any?`。
- 对可见源码中的公开顶层非泛型 Kotlin 类和对象，PSI 先按声明方法名和参数个数筛选
  候选。编译器按 K2 已解析的参数、返回值和可变参数形态再次检查。签名不符会在
  Kotlin 调用处报告 `KGO_INTERFACE`。兼容的 Go 方法可以直接调用。需要整数宽度、
  多返回值或 `GoError` 转换时，调用方生成局部转发类型，原类导出的 Go 方法不变。
  私有类、嵌套类、仅继承未重写的方法以及泛型类请显式实现可用的具名接口。
  该便捷路径用于函数或具体接收者的方法参数，不会改变 Kotlin 的通用子类型规则。
- 对 `interface{ String() string }`，可以声明 `fun string(): String` 或重写
  `toString()`。如果两者都声明，选用实际导出为 Go `String()` 的方法。两个方法都被
  改名时会提示歧义。可以在 `string()` 上标注 `@gokotlin.GoName("Plain")`，
  让 `toString()` 保留 `String()`。仅从 `Any` 继承的默认 `toString()` 不会
  让普通类满足这个接口。

### Go 具名函数

可转换的 Go 具名函数在 K2 中投影为 `fun interface`。原生值仍为原来的 Go 定义类型，
保留额外方法。调用位置可以传 lambda、Kotlin 函数变量、可兼容的函数引用或已构造的 Go
回调。显式构造仍可使用。返回 `(T, error)` 的回调应提供 `Pair<T, GoError?>`。
以下用法对应 pgx v5。

```kotlin
import go.github.com.jackc.pgx.v5.Rows
import go.github.com.jackc.pgx.v5.collectRowsOrThrow
import kotlin.go.GoSlice

fun collect(rows: Rows): GoSlice<Int> =
    collectRowsOrThrow<Int>(rows) { 42 to null }
```

- 单个回调可以使用尾随 lambda。多个回调可按原可变参数顺序放在括号内。
  如果回调自身是可变参数函数，lambda 的最后一个参数是 Kotlin 数组。
  最后一个元素类型需要有直接的 Go 存储表示。
- 只在能完整表达签名和转换的条件下提供自动适配。含不可见类型的回调无法在调用方
  重新构造。需要保存指定 Go 类型的值时，仍可写 `HandlerFunc { ... }`。
- 接口匹配和 lambda 转换都在 Kotlin AmiGo 内完成。MixGo 继续接收普通 Go AST。

### 通过 any 传递 Go 函数别名

有些 Go 框架在运行时检查回调类型。以 [Fiber v3 示例](../examples/web/fiber/Main.kt) 为例，
`Handler` 是 `func(Ctx) error` 的别名。注册方法接收 `any` 或 `...any`，无法从形参推断回调的签名。
在 Kotlin 中显式保留 Go 别名，让编译器在调用边界将 `GoError?` 转回原生 `error`。

```kotlin
import go.github.com.gofiber.fiber.v3.AppPtr
import go.github.com.gofiber.fiber.v3.Handler

fun install(app: AppPtr) {
    val handler: Handler = { ctx -> ctx.sendString("ok") }
    app.get("/health", handler)
}
```

这条转换适用于编译器可识别的 Go 函数别名。若中途擦除为 `Any?` 或普通 Kotlin 函数类型，
调用处可能已经没有足够信息还原 Go 签名。

## Go 泛型类型集

Go 的 `T interface{ int | string }` 表示允许的类型集合。kgo 保留泛型签名，可以显式传入
类型参数，也可以由 Kotlin 从实参或返回值的预期类型推断。默认值是变长参数时，省略它也能调用。

```kotlin
import go.github.com.gofiber.fiber.v3.Ctx
import go.github.com.gofiber.fiber.v3.getReqHeader
import go.github.com.gofiber.fiber.v3.params
import go.github.com.gofiber.fiber.v3.query
import kotlin.go.GoSlice

fun read(ctx: Ctx) {
    val page = query<Int>(ctx, "page", 1)
    val enabled = query(ctx, "enabled", false)
    val id = params<Long>(ctx, "id")
    val weight: Double = getReqHeader(ctx, "X-Weight")
    val tag = query<GoSlice<UByte>>(ctx, "tag").decodeToString()
    println("$page $enabled $id $weight $tag")
}
```

- 绑定器从具名或匿名接口中收集候选类型，跟随别名、嵌入和跨包引用。它在 Go 的
  `go/types` 中用完整约束逐项验证，因而保留交集的限制。私有约束名称不会成为 Kotlin 调用方的依赖。
- `int` 只接受 Go 的 `int`，`~int` 还接受底层类型为 `int` 的 Go 定义类型。
  泛型实参决定实际的 Go 类型，`Int` 对应 `int`，`UInt` 对应 `uint`。
  `int32`、`uint32`、`uintptr` 可分别用 `GoInt32`、`GoUInt32`、`GoUintptr` 表示。
  `[]byte` 对应 `GoSlice<UByte>`。不会把不同位宽强行合并为一个重载。
- 生成的 `@gokotlin.GoTypeSet` 供 kgo 使用。K2 完成类型推断后，构建与 kCore 分析进程
  在同一处校验调用和泛型类实参，违反约束会在 Kotlin 源码处给出 `KGO_TYPE_SET`。
  独立的 Kotlin/JVM 编译器不执行这项检查。单独的 `comparable` 会预先拒绝可确认不能
  比较的 Go 切片、映射、函数和结构体。依赖具体实例化布局的可比较性由 Go 最终检查。
- `S ~[]E` 和 `M ~map[K]V` 这类依赖其他类型参数的容器仍由元素类型重建。闭合的
  `~[]byte` 等约束保留自己的类型参数。只能表达部分候选时仅开放可表示的类型。
  带方法限制的开放类型集、任意依赖型联合和复杂匿名布局仍有限制。对于空集或没有可用候选的
  声明，`kgobind` 会输出 `omitted` 原因。升级时需要一起重建 Go 绑定器和 Kotlin 引擎。

[独立验证用例](tests/verify_typesets.py)覆盖正例和非法实参。
[Fiber 请求测试](../examples/web/fiber/parameters_test.kt)同时使用框架的泛型函数和
`gofiber/utils/v2` 的私有类型集。

## 选择错误处理方式

| 用法 | Go 返回 `(T, error)` 时 | 适合的场景 |
| --- | --- | --- |
| `parse(text)` | `Pair<T, GoError?>` | 需要检查部分结果 |
| `parseOrThrow(text)` | 成功返回值，失败抛出 `GoError` | Kotlin 的 `try/catch` |
| `parseResult(text)` | `Result<T>` | 显式处理成功或失败 |

每次调用只执行一次 Go 函数。原始视图保留所有返回值。单独的 `error` 映射为
`GoError?`，`(T, U, error)` 映射为 `Triple<T, U, GoError?>`。不要假设所有
Go 函数在出错时都返回零值。若 Go 包已声明同名函数，真实声明优先，生成的
辅助函数按需在名字末尾添加 `_`。接口的辅助视图是可导入的扩展函数，Kotlin
类只需实现原始方法。

```kotlin
import go.io.Reader
import go.io.eof
import kotlin.go.GoSlice

class LastByte : Reader {
    override fun read(p: GoSlice<UByte>): Pair<Int, GoError?> {
        if (p.isEmpty()) return 0 to eof
        p[0] = 65u
        return 1 to eof
    }
}
```

将这个类交给 Go 的 `io.Reader` 后，Go 能同时收到一个字节和原始的 `io.EOF`。
调用方应先消费 `n` 个字节，再处理 `err`。

## 标量宽度和文本

Go `int`、`uint` 和 `rune` 进入 Kotlin `Int`、`UInt` 和 `Char` 时，按 32 位有符号、32 位无符号和 16 位无符号范围检查。整型越界抛出 `ArithmeticException`，字符越界抛出 `IllegalArgumentException`。载体仍是 Go 原有的类型。需要无损传递较大整数时，让 Go 入口返回 `int64` 或 `uint64`。需要完整 Unicode 码点时可以由 Go 返回 `int(r)`，或显式导入 `kotlin.go.runes` 获得 `List<Int>`。见[混编测试](tests/fixtures/scalars/Main.kt)和[迁移说明](../docs/dialect-audit.md)。

## 值、指针和写回

| Go 声明 | Kotlin 视图 | 语义 |
| --- | --- | --- |
| `url.URL` | `URL` | `URL()` 创建零值。赋值、传参和返回按值复制 |
| `*url.URL` | `URLPtr?` | 指针可为空。已确认非空的返回使用 `URLPtr` |
| `type A = Point` | `typealias A = Point` | 使用目标类型的身份 |
| `type Distance int` | `Distance` | 保留独立的具名类型和方法 |
| `type Hook func(int) int` | `Hook` | 保留方法集，可以构造和调用 |
| `*int`、`*int32` | `Ptr<Int>?`、`Int32Ptr?` | 保留实际指针。宽度不同时在读写位置转换 |
| `[]byte`、`[]int`、`[]Point` | `GoSlice<UByte>`、`GoSlice<Int>`、`GoSlice<Point>` | 复制切片头，共享元素 |
| `[][]string`、`[]*Point` | `GoSlice<GoSlice<String>>`、`GoSlice<PointPtr?>` | 每一层保留 nil 状态，指针槽位可以为 null |
| `[]io.Reader`、`*[]string` | `GoSlice<Reader?>`、`Ptr<GoSlice<String>>?` | 保留空接口、空指针和指向 nil 切片的指针之间的区别 |
| `[]int32`、`[]uint32`、`[]uintptr` | `GoSlice<GoInt32>`、`GoSlice<GoUInt32>`、`GoSlice<GoUintptr>` | 保留原生宽度。在元素上调用 `toInt()`、`toUInt()`、`toULong()` 读取 |
| `map[string]int` | `kotlin.go.GoMap<String, Int>` | 使用 Go 的键比较和缺键零值，`containsKey` 可以区分缺键 |
| `io.Reader` | `Reader` 或 `Reader?` | 保留接口值。空接口和装有有类型空指针的接口可以区分 |

```kotlin
import go.net.url.URL
import go.net.url.URLPtr

fun withHost(url: URL, host: String): URL {
    var copy = url
    copy.host = host
    return copy
}

fun changeHost(url: URLPtr, host: String) {
    url.host = host
}
```

`value.address()` 取得真实可写位置的地址，`pointer.deref()` 读取一个值副本。
`val` 绑定一个指针时仍然可以修改指向的对象。值上的指针接收者可能保存地址，
所以只允许在可取址的 `var` 等位置隐式调用。只读绑定、临时值和仅能通过 setter
写回的位置不能隐式借出地址。数组、原生 map 和可写属性上的普通字段更新支持
逐层复制和写回，例如 `places[nextKey()].position.x++`，键和接收者只求值一次。
复制遵循 Go 的浅复制规则。指针、切片和 map 指向的内容可能仍然共享。

`GoMap.asMutableMap()` 可取得共享内容的 Kotlin 集合视图。导入 `kotlin.go.asGoMap`
可从 `MutableMap` 切回 Go 视图。原生 nil map 沿用 Go 的写入规则，直接写入会失败。

## 原生切片

激活 Kotlin/Go 后，用 `go -C examples/slices run .` 运行 [CSV 混编示例](../examples/slices)。
Go 将 `[][]string` 交给 Kotlin，Kotlin 修改名字后 Go 读到相同的内容。

从 Kotlin AmiGo 0.4.0 起，`kotlin.go.GoSlice<T>` 实现 `List<T>` 和 `RandomAccess`。
具体类型保留原始 `[]T`，嵌套下标可以直接读取 Go 返回的行。下面的 `readAll`
保留错误发生前已经读出的数据，`readAllOrThrow` 与 `readAllResult` 也使用相同的切片类型。

```kotlin
import go.encoding.csv.newReader as csvReader
import go.io.Reader
import go.strings.newReader
import kotlin.go.*

fun main() {
    val reader = csvReader(newReader("Ada,42\nBob,7\n"))
    val result: Pair<GoSlice<GoSlice<String>>, GoError?> = reader.readAll()
    val (rows, err) = result
    check(err == null)
    val view: List<List<String>> = rows
    val first = rows[0]
    rows[0][0] = "Grace"
    check(view[0][0] == "Grace")
    rows[0] = goSliceOf("Lin", "9")
    check(first[0] == "Grace" && view[0][0] == "Lin")
}
```

### 读、写与类型判断

- `GoSlice<T>` 可以通过 `set` 替换元素，类型参数保持不变。`GoSlice<String>` 可以赋给
  `List<Any>`，也可以赋给 `GoSlice<out Any>`。这两个视图都不允许写入任意 `Any`。
- 传给 `List`、`Collection`、`Iterable` 或 `Any` 时，编译器按需构造共享视图。协变转换
  逐项读取，原切片的修改对视图可见。`is GoSlice<*>` 和 `as? GoSlice<*>` 可以识别
  切片来源。`MutableList`、`MutableCollection` 和 `MutableIterable` 的检查均返回 false。
  Kotlin 数组、普通列表和 `subList` 不具有切片类型。
- 两个切片视图的 `==` 按 List 内容比较。`===` 根据元素类型、底层起点、长度和容量判断
  是否为同一个切片头视图。Go 可让空存储或大小为零的元素共用地址，不能据此推断独立的 Kotlin 对象身份。
- 同模块的泛型函数可以按切片类型特化。跨模块时，Kotlin 泛型的直接类型参数和支持的
  `List<T>` 或 `GoSlice<T>` 输入在调用点保留切片标记。对更深的泛型嵌套、可变容器或
  原本就由 Go 的 `any` 擦除的值，建议在接口上明确声明切片类型。
- `nilGoSlice<T>()` 与 `emptyGoSlice<T>()` 的长度都是 0，按列表内容比较相等。
  只有前者的 `isNil` 为 true。Kotlin 的 `GoSlice<T>?` 还能表示 `null`。
  `GoMap<String, GoSlice<String>>` 缺键时返回 nil 切片。用 `containsKey` 区分
  缺键与存在但值为 nil。`http.Header` 和 `url.Values` 的 `get(key)` 保留 Go 方法，
  `value[key]` 则读取整个切片。
- `append(element)` 返回新切片，原长度保持不变。容量足够时共享数组，超过容量时由
  Go 分配新数组。`window(low, high)` 按 Go 的容量取左闭右开区间，`subList` 只允许
  当前长度内的范围。两者都保留共享元素。读取或替换元素越界会抛出 `IndexOutOfBoundsException`。

### 旧代码迁移

- 旧版显式返回 `Array<String>` 的函数可以改成 `GoSlice<String>` 或 `List<String>`。
  保留原返回类型时可用 `slice.asArray()` 取得共享数组视图。`Array<T>.asGoSlice()`
  反向共享普通引用数组。`List<T>.toGoSlice()` 显式复制外层元素，不隐式把只读列表借给 Go。
- 直接调用 Go 函数和具体类型方法时，生成器为常用数组参数保留兼容重载。
  `Array<Array<T>>` 会新建外层切片头数组，行内容仍然共享。Go 如果需要替换整行，
  应传入 `GoSlice<GoSlice<T>>`。新代码统一使用切片参数可以避免混合数组和切片的重载限制。
- `[]byte` 元素为无符号字节。写入用 `buffer[0] = 65u`。`ByteArray.asGoSlice()` 和
  `GoSlice<UByte>.asByteArray()` 共用内存，`decodeToString()` 可以直接调用。
  实现 Go 接口时，按 `go kgobind` 的原始方法签名声明切片参数和返回值。
- `[]*T` 允许单独的 nil 元素。按需使用 `rows[i]?.field` 或判空，不能把每个指针都
  推断成非空。`[]string` 仍是 `GoSlice<String>`。此版本未引入平台类型 `T!`。
- `type IP []byte` 等具名类型保持自己的方法集与类型身份。用 `ip.asGoSlice()`
  获取共享视图。`Int.toGoInt32()`、`UInt.toGoUInt32()`、`ULong.toGoUintptr()`
  用于在物理宽度不同的切片中写入元素。

在源码树中运行 `python3 -B toolchain/tests/verify_slices.py` 可以检查双向调用、
运行时类型、可空性、负例与跨模块签名。先在当前终端激活 Kotlin/Go。

## 工具和缓存

```sh
go kgobind
go kgobind -model
KGO_TRACE=1 go build .
```

- `go kgobind` 输出由逻辑文件名映射到 Kotlin 声明文本的 JSON。它与 K2 共用生成器，
  无需当前用户函数体已通过类型检查。声明旁边的 `// go-source` 记录 Go 位置。
- `go kgobind -model` 输出按 Go 导入路径索引的类型模型，包含声明签名、字段、别名、
  类型参数和约束。`native.sources` 给出文件、行和列，`native.types` 包含可比较性和值、
  指针方法集。递归引用使用类型名和包路径表示。IDE 可用声明建立 PSI，并从模型导航回 Go。
  `GoSlice` 属于 Kotlin/Go 标准库，声明源码位于所选引擎的
  `gokotlin-compiler.jar!/gokotlin-stdlib/kotlin/go/GoSlice.kt`。读取该文件可以获得
  `List<T>` 父接口、下标写入、工厂和可用的扩展函数。字节解码扩展在同目录树的
  `kotlin/text/GoBytes.kt` 中。当前版本没有安装或替换 IntelliJ 插件。
- Go 包缓存考虑绑定工具、SDK、目标平台、构建标签、模块版本、替换以及 Go 选中的源码。
  模型变化会使对应的 K2 缓存失效。受支持的包限定符写法包括
  `import go.github.com.google.uuid as ids`，然后调用 `ids.newString()`。
  类型仍然单独按名字导入。

## 空值、复数与多返回值

`nil` 允许性由原生类型、已登记契约和可验证的分配事实决定。普通 Go 注释不会改变返回值的空值契约。
返回结构体指针的查询默认可空。只有函数体为单个直接返回分配表达式，或存在明确契约时，
才提供非空返回类型。识别 `&T{...}`、内建 `new`、`make` 和函数字面量，不相信被遮蔽的同名函数。
即使 Go 返回的 error 为 nil，另一个结果也可能为空。原始入口保留可空指针。只有已登记成功
契约的 `OrThrow` 入口才提供非空结果，例如 `os.Open`。其他调用需要非空时请在 Kotlin 调用点显式检查。
部分旧代码会因此收到 K2 诊断。带标准锁或已识别 noCopy 标记的命名结构体不再提供按值构造
与指针解引用复制。对这类对象使用指针入口。

`kotlin.go.GoComplex64`、`GoComplex128` 分别保留原生复数布局，使用 `complex64`、`complex128` 构造，
通过 `real`、`imaginary` 访问分量，也可以使用 `toComplex64()` 或 `toComplex128()` 转换。
浮点分量宽度分别为 Float 和 Double。

当普通函数或具体方法返回超过三个值时，使用生成的具名结果类。它按声明顺序提供
`componentN`，未命名槽使用 `value1` 等名称。以下代码对 Go 的 `(*net.UDPConn).ReadMsgUDP`
执行一次调用，在出错时仍然可读部分结果。

```kotlin
val message = socket.readMsgUDP(buffer, control)
val (n, oobn, flags, address, error) = message
```

在原始入口中，末尾的 error 映射为 `error: GoError?`。`readMsgUDPOrThrow` 检查错误后返回普通值，
`readMsgUDPResult` 返回 Kotlin Result。四个及以上返回槽的载体使用 Go 内联结构布局。
[网络测试](tests/fixtures/netresults/Main.kt)使用未连接的套接字测试错误分支。
[投影测试](tests/fixtures/contracts/Main.kt)同时覆盖部分成功、宽度转换、调用次数和解构。

无嵌入且字段全部导出的匿名结构体可按字段顺序、标签和实际布局投影为值类型。可在可写位置
更新字段并传回 Go。泛型调用返回多个结果时可以直接解构，类型实参与参数转换沿用普通调用的规则。

## 适用范围

- 同包 Go 文件先提取语法声明。具名回调和匿名接口可在不读取函数体的情况下补做
  类型检查，支持由内建类型和本包已知类型构成的完整签名。混编包中依赖尚未注入的
  Kotlin 声明或尚未解析的外部类型的签名可能不可用。最后仍由 Go 对注入结果做完整检查。
- 支持常见的泛型函数、泛型结构体、回调、具名类型和接口。依赖型联合约束、含私有或嵌入字段的匿名结构体、
  特殊指针组合、需要逐项转换的嵌套容器和多返回值回调仍有限制。遇到未映射声明时请同时检查生成文件的 `omitted` 说明和原始模型。
- 不保证对所有方法推断无副作用，也不能识别所有 Go 库自定义的不可复制约定。含锁等不可复制
  对象请使用指针。原生值不提供 Kotlin 引用身份。
