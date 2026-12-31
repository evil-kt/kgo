# Kotlin 公共标准库的 Go 实现

本分支以 Kotlin 2.5.0 的 commonMain 为主要对照面，保留 Kotlin 2.4.21 编译引擎。公共声明和高阶函数位于 [stdlib/src/kotlin](../stdlib/src/kotlin)。[协程基础 API](../stdlib/src/kotlin/coroutines) 属于标准库。任务、调度器、通道与 Flow 属于额外的 [kotlinx.coroutines API](../stdlib/src/kotlinx/coroutines)，详见 [挂起函数与结构化并发](COROUTINES.md)。

## 实现位置

| 范围 | 当前行为 | 实现入口 |
| --- | --- | --- |
| 数值 | Int、UInt 使用 32 位运算，Char 使用 16 位无符号代码单元。边界转换区分截断、饱和、NaN 和无穷。Number 可以由用户类实现 | [基础运算](../compiler/backend/src/main/kotlin/gokotlin/backend/codegen/KotlinGoPrimitives.kt) · [Go 辅助函数](../rt/kgoabi) |
| 数组 | 泛型 Array 共享带身份和元素类型的存储，基本类型数组保留 Go 切片。普通相等比较数组身份，contentEquals 比较直接元素，contentDeepEquals 可深入嵌套数组。asList 与有符号、无符号视图保留共享存储。展开参数复制数组 | [数组](../stdlib/src/kotlin/Array.kt) · [共享存储](../rt/reference_array.go) · [原地操作](../rt/reference_array_ops.go) · [视图](../rt/array_views.go) |
| 集合 | 读写列表共享对象。ArrayList、HashMap、LinkedHashMap、HashSet、LinkedHashSet 有独立的 Kotlin 类声明。subList 和 asReversed 可回写，映射的键、值和条目可作为视图。支持用户实现的抽象集合、迭代器、分组、可变目标集合和排序 | [公共声明](../stdlib/src/kotlin/collections) · [列表](../rt/klist.go) · [哈希集合](../rt/hashmap.go) |
| 惰性序列 | 支持生成器、用户实现的 Sequence、迭代器工厂、惰性变换和短路终止。sequence 和 yield 使用续体 | [序列](../stdlib/src/kotlin/sequences) · [生成器](../rt/sequence_builder.go) |
| 文本 | String 以 Go string 传递。下标、长度、切片按 UTF-16 工作。允许单独的代理项在 Kotlin 内部往返。CharSequence 可以引用 StringBuilder 或用户类 | [文本库](../stdlib/src/kotlin/text) · [代码单元](../rt/internal/text16) · [动态字符序列](../rt/char_sequence.go) |
| 正则 | 常规模式用 Go regexp。扩展执行器处理前后断言、反向引用、原子组、字素和规范等价等情况 | [Regex](../rt/regex.go) · [解释器](../rt/internal/regexvm) |
| 范围与随机 | 区间、开区间、步进、定种子随机和自定义 nextBits。浮点区间遵守 IEEE 比较 | [区间](../rt/progression.go) · [随机源](../rt/random.go) |
| 时间与标识 | Duration、Instant、时间源、Clock、测量、UUID、Base64 和十六进制格式 | [时间](../stdlib/src/kotlin/time) · [UUID](../stdlib/src/kotlin/uuid) · [编码](../stdlib/src/kotlin/io/encoding) |
| 异常与资源 | throw、try 表达式、按类型捕获、finally、Result、use、AutoCloseable 和受抑制异常。导出到 Go 可使用 @Throws | [异常](../rt/throwable.go) · [Go 调用边界](../rt/gocall.go) |
| 类与属性 | 支持类令牌、常用 typeOf 信息、属性引用、只读和可变委托、lazy 及可观察委托 | [反射令牌](../compiler/backend/src/main/kotlin/gokotlin/backend/codegen/ReflectionTokens.kt) · [属性](../rt/property_reference.go) |
| 并发基础 | 原子值、原子数组和 Volatile 访问。复合操作应使用 CAS、原子更新或互斥锁 | [原子操作](../rt/atomics.go) · [锁](../rt/permits.go) |

## 异常诊断与平台差异

Kotlin AmiGo 0.5.0 的编译器与同版运行时配套使用。升级时请同时更新显式指定的 `rt` 模块。单模块可继续使用 MixGo 0.3.0，跨模块构建需要 MixGo 0.4.0。

[ADR 0056](../docs/adr/0056-kotlin-go-diagnostics.md)记录十个历史程序在 Go、JVM、JS 上的实际差异。转换错误使用可识别的 Kotlin 类型名。打印堆栈时，运行时恢复包名、所属类和函数名，折叠编译产生的相邻父帧，保留真实的递归调用。未登记的原生 Go 代码保留原符号。`./kgo diagnostics` 会校验全部十项，包括标记为无需处理的七项。

## 类型检查与对象身份

`Array<String>::class` 和 `Array<Int>::class` 都显示为 `kotlin.Array`，比较时会核对元素类型。K2 只在 Kotlin/Go 目标上启用了泛型数组类字面量。运行时依据原始存储判断数组的类型，因此空数组、全空值数组和经过协变转换的数组都能保留各自的类型。`Number`、`CharSequence`、`Comparable` 在 Go 中可能同样表示为 `any`，[数组元素类型](../rt/array_component.go)保留了区分它们所需的标记。对投影视图的写入也会核对原始类型。

[迭代协议的转换](../rt/iteration_casts.go)区分 `Iterable`、`Iterator`、`ListIterator` 和 `Sequence`。执行 `is` 以及 `KClass.isInstance` 不会调用用户的迭代器工厂。经 `as?` 和 `KClass.cast` 取得的迭代器保留原游标，转换一次性序列不会提前消费它。对照用例覆盖[数组](tests/compat/arraycomponents/Main.kt)、[集合](tests/compat/reflectioncollections/Main.kt)、[迭代位置和删除](tests/compat/erasediteration/Main.kt)及[自定义迭代类](tests/compat/erasedviews/Main.kt)。

[泛型反射](tests/compat/typeparameters/Main.kt)会保留非具体化类型参数的声明位置、名称、型变和上界。递归上界可以引用同一个参数。`typeOf<List<T>>()` 的内部参数仍表示声明中的 `T`。星投影的映射、属性委托的基类视图和逆变续体共享底层对象，见[映射与委托](tests/compat/abstractviews/Main.kt)和[续体视图](tests/compat/continuationviews/Main.kt)。

[运行时类型测试](tests/compat/runtimeclassifiers/Main.kt)会检查具体值经过 `Any` 或星投影之后的类型。数字区间和步进序列在 Go 中共享存储，只有真正的区间才通过对应的区间类型检查。对用户实现的[区间视图](tests/compat/rangeviews/Main.kt)做类型判断不会提前求值边界属性。

[ArrayDeque 的类型转换](tests/compat/dequecasts/Main.kt)和[子列表视图](tests/compat/dequeviews/Main.kt)共享原始队列，迭代器能看到内容和结构版本的变化。[原子引用](../rt/atomic_reference.go)和原子数组的投影也共用同一份存储。`AtomicReference<Int>` 和 `AtomicInt` 各自有独立的类型标记。

`Pair`、`Triple`、`IndexedValue`、`TimedValue` 和 `KTypeProjection` 提供[成员 copy 与解构](tests/compat/datacopies/Main.kt)。`withIndex()` 在需要对象的场景中保留每个 [IndexedValue 的身份](tests/compat/indexedidentity/Main.kt)。改变元组的 Go 泛型实参时，[弱引用表](../rt/tuple_identity.go)将投影对应到同一个 Kotlin 对象，表项不会持有原对象或其字段。普通的 `copy()` 创建新对象。

### 查询与取值的顺序

`Iterable.any()` 与 `none()` 只检查可用性。已知大小的集合可以直接查空，其他来源只调用迭代器的 `hasNext()`。在 `Iterable` 变量中保存的列表仍可通过下标实现首项、末项、单项和 `elementAt` 查询。见[迭代器计数](tests/compat/nonconsuming/Main.kt)、[索引访问](tests/compat/iterableedges/Main.kt)和[可空集合](tests/compat/traversalcasts/Main.kt)。

[序列读取器](../rt/sequence_reader.go)区分取得迭代器、检查下一项以及取值三个动作。`map` 和 `onEach` 在取值时执行。`filter` 可能需要提前读取元素来判断是否有符合条件的项。`zip` 先检查两侧可用性，避免无谓调用较长一侧的 `next()`。`Iterator.asSequence()` 只借用原来的迭代器。提前结束不会自行调用用户实现的 `close()`。来自原生 Go 迭代函数的适配器在需要时用 `iter.Pull` 实现预读。

负下标的 `Sequence.elementAtOrNull` 可以在源未启动时结束。`reduce`、`last` 和可比较元素的极值计算逐项处理，保留用户回调和取值的先后关系。对照用例包括[映射与配对](tests/compat/sequenceeffects/Main.kt)、[委托与单次消费](tests/compat/sequencechecks/Main.kt)和[终端操作](tests/compat/sequenceterminals/Main.kt)。

### 枚举的首次使用

带有构造逻辑的枚举在 Kotlin 首次需要实例时初始化。直接读取 `Enum.ENTRY.name` 时，Kotlin 可以把名称折叠成字符串常量。读序号、调用方法或传递实际枚举值时仍会触发初始化。见[枚举元数据测试](tests/compat/enummetadata/Main.kt)。按声明顺序逐项执行参数表达式、属性初始化和 `init` 块，最后初始化伴生对象。初始化由 [ClassInit](../rt/classinit.go) 保护，多个并发读取者共用一份结果。第一轮初始化失败后，后续访问不会重复执行构造逻辑。见[初始化顺序](tests/compat/enumlifecycle/Main.kt)和[并发读取](tests/compat/enuminitworkers/Main.kt)。

Go 端保留具名整数常量，可继续用作 `const` 和 `switch` 的分支。单独引用 Go 常量不会执行代码。由 Go 首次调用枚举方法、属性访问器或 `valueOf` 入口时，会先确保枚举已初始化。参见[混编示例](tests/fixtures/enumbridge)。

### 注解和契约

Kotlin 代码中显式调用注解构造器，会生成携带类型名和有序参数的[注解实例](../rt/annotation.go)。成员读取保留参数的类型，数组成员按内容参与相等比较和哈希计算。用 `is`、`when` 和 `KClass.cast` 区分注解时会核对 Kotlin 类型名。见[注解参数](tests/compat/annotations/Main.kt)和[分支与转换](tests/compat/annotationtypes/Main.kt)。声明上的注解仍按其用途由前端、后端或绑定工具处理。没有实现 JVM 在运行时遍历任意类的注解元数据的功能。

[扩展契约](tests/compat/extendedcontracts/Main.kt)由 K2 在类型检查时使用。条件、调用次数和返回值信息可用于智能转换与确定赋值分析。契约描述本身不执行用户代码。`InvocationKind` 在普通表达式中仍可作为枚举使用。

## Go 适配边界

- Kotlin 类实例通常通过指针或接口传递，原生 Go 结构体保留值语义。可写回的嵌套位置由编译器保留求值顺序并逐层写回。
- Kotlin 的 `Int` 与 `UInt` 在 Go 签名中保留 `int` 和 `uint`。直接投影的 Go 标量超过 32 位范围时抛出 `ArithmeticException`。投影为 `Char` 的 `rune` 超过 16 位范围时抛出 `IllegalArgumentException`。Go 的 `int32` 和 `byte` 有单独投影。详见[边界与迁移说明](../docs/dialect-audit.md)。
- `Array<T>` 在 Kotlin 调用之间传递 `*rt.KArray[T]`，类型投影保留原始数组身份。集合向过大的目标数组复制时，即使 Go 元素为 `int` 或 `string`，第一个多余位置也能记录真正的 `null`。通过可空视图和 `contentToString()` 可观察这个位置。写入 `0` 或 `""` 后会清除标记。
- [顶层函数的 Go 入口](../compiler/backend/src/main/kotlin/gokotlin/backend/codegen/ArrayBoundary.kt)把直接的泛型数组形参和结果表示成 `[]T`。通常可以共享传入切片的元素。发生类型投影时可能需要复制。原生 `[]int` 或 `[]string` 只能表示具体数值，无法带出额外的空槽标记。经过 Go 的切片边界重新传入时也无法精确保留 Kotlin 对象身份。对象属性、嵌套类型和方法可能直接暴露运行时类型。`IntArray` 等基本类型数组继续使用原生切片。
- [泛型虚方法](../compiler/kgo/src/main/kotlin/kgo/VirtualSpecialization.kt)按本次编译里调用点的具体类型为整个覆写链生成相同签名，保留动态分派和 `super` 调用。依赖库的协程协议方法保留运行时入口。请勿从 Go 调用编译器产生的特化方法名称，这些名称会随调用点变化。
- 列表、集合和映射的 Kotlin 对象表示分别使用 `*rt.KList[T]`、`*rt.HashSet[T]` 和 `*rt.HashMap[K,V]`。Go 原生 map 的可表示键值组合可通过签名投影互通。Go map 的迭代顺序不提供插入顺序保证。需要固定输出时使用有序工厂或显式排序。
- 返回 `Pair` 或 `Triple` 的普通函数和类方法有一条保留对象的 Kotlin 调用路径。Go 入口才拆开元组。可空元组用非空引用分量的 `nil` 表示缺失，没有这种分量时会追加 `ok bool`。带 `@Throws` 的入口把错误放在最后。见[桥接实现](../compiler/backend/src/main/kotlin/gokotlin/backend/codegen/TupleBoundary.kt)、[方法与接口测试](tests/compat/membertuples/Main.kt)和[跨包测试](tests/fixtures/tuplebridge)。挂起结果通过续体传递一个对象。
- 部分 Go 多返回值可投影为 Pair、Triple 和可空 GoError。保留错误出现时的部分有效返回值。可用 [混编测试](tests/verify_native.py) 检查本地 Go 函数、外部包、可变切片和可变参数。
- 调用需要运行时的应用时应使用本分支的 [rt](../rt/go.mod)。配套客户端为未显式声明依赖的工程管理临时 modfile，直接走 SDK 的工程请在 go.mod 中明确指定本地 replace。模块路径保留上游名称，不能假定上游发布版本包含本分支的新 API。

## 可选的 Go 扩展

[标准库扩展](../stdlib/ext) 沿用上游的九组 Kotlin API，覆盖并发工具、文件、外部命令、HTTP、HTTP 测试、JSON、结构化日志、SQL 和 Go 测试辅助函数。它们属于 Kotlin/Go。使用 `gokotlin.http` 或其他扩展时，[K2 桥接](../compiler/kgo/src/main/kotlin/kgo/ExtensionBindings.kt) 通过 Kotlin 语法树识别引用，调用随 Kotlin AmiGo 分发的 `kgo-bind`。它只在临时模块读取选定 Go SDK 的声明，也会补入跨包继承的接口。目标平台和构建标签随本次构建传入。普通 Kotlin 工程不需要运行该工具。MixGo 宿主不解读这些包名。

导入扩展时，直接引用的 Go 标准包会得到更丰富的类型和方法。对于已有的本地签名映射，`go.strconv.atoi` 仍返回含错误的 Pair，`go.sort.ints` 仍接收 IntArray。发生名称冲突时，扩展的抛错版本使用 `OrThrow` 后缀，其他版本使用 `Kotlin` 后缀，重名时继续追加下划线。可参照[扩展测试](tests/fixtures/extensions/Main.kt)。第三方模块保留原有的签名投影。

`@GoTags("json")` 允许 Go 的编码器访问可见属性的存储字段。用 `@GoTag.Json(name = "items")` 指定序列化字段名。私有属性不会因此导出。列表、映射、集合和双端队列有专用的 [JSON 适配](../rt/collection_json.go)。Go 侧仍遵循 encoding/json 的可表示范围，例如 JSON 对象的键需要能转换为文本。`gokotlin.testing` 提供额外的 Go 测试辅助函数。

## 用 go test 运行 Kotlin 测试

`./kgo -C examples/kotlintests test -v -race ./...` 会同时发现 [Kotlin 测试类](../examples/kotlintests/calc/Arithmetic_test.kt)、[顶层测试函数](../examples/kotlintests/calc/ArithmeticChecks.kt)和 [Go 测试](../examples/kotlintests/calc/glue_test.go)。激活客户端后也可直接使用以下命令。

```sh
(
  . ./build/kgo/activate
  cd examples/kotlintests
  go test -list . ./calc
  go test -run '^TestArithmetic_structured$' -v ./calc
  go vet ./...
)
```

- 用 `_test.kt` 文件存放测试代码和辅助函数。构建和运行生产应用时跳过这些文件。其他名字的 Kotlin 文件含有 `@Test` 声明时，编译器把整个文件归入测试源，建议把生产声明单独放置。
- `@BeforeTest`、`@AfterTest` 在每个用例前后执行。类中的用例各自获得一个新实例。`@Ignore` 会出现在 Go 测试的跳过记录里。顶层 `@Test fun checkValue()` 对应 `TestCheckValue`，类内方法对应 `Test类名_方法名`。测试协程使用 `@Test fun parallel() = runBlocking { … }`。
- 测试导入单独计算，循环包仍在原始包执行测试。Kotlin 测试可以调用同包 Go 测试里的可投影辅助函数。测试入口、文件归属和原始位置都保存在 K2 缓存里。详见[端到端验证](tests/verify_kotlin_tests.py)。
- 此功能需要声明 `test-units-v1` 的 MixGo。日常编译、测试和 vet 读取 AST。指定 `-cover` 时，Go 自带的覆盖率工具需要文本，宿主只在 Go 的临时构建目录里准备生产单元的 Go 形式。统计结果是 Go 语句覆盖率，不能直接当作 Kotlin 行覆盖率。报告中的 `mixgo-*.bir.go` 对应临时生成的视图。

## 字符串与正则

字符串保留 Kotlin 的 UTF-16 下标，Go 侧用字符串承载。切出一半代理对时，[内部表示](../rt/internal/text16/text.go)会保留该代码单元。`encodeToByteArray` 与[控制台输出](../rt/console.go)在产生 UTF-8 时处理未配对的代理项。连续两次 `print` 可以分别写入代理对的前后两半，`println` 会结束这一行的编码。

[正则编译](../rt/regex_modes.go)处理作用域标志、引用区间、行终止符和占有量词。[字符类](../rt/regex_sets.go)在构造阶段处理嵌套、交集与类别。可直接表示的模式使用 Go `regexp`。前后断言、反向引用、规范等价和字素匹配等路径由[扩展执行器](../rt/internal/regexvm)处理。返回给 Kotlin 的范围指向原始输入，保留原文和 UTF-16 下标。扩展执行器对搜索工作量、嵌套层数与捕获空间设有上限，超过限制时会报告异常。

[正则对照程序](tests/compat/regexmatrix/Main.kt)检查 26,856 个模式、标志与输入组合。它比较两端的编译结果、有效选项、整串匹配、子串搜索、连续匹配和各捕获组范围。参考行为来自 [Kotlin Regex](https://kotlinlang.org/api/core/kotlin-stdlib/kotlin.text/-regex/) 和 [JDK 25 Pattern](https://docs.oracle.com/en/java/javase/25/docs/api/java.base/java/util/regex/Pattern.html)。

```sh
./kgo conformance --race --vet regex regexunicode regexmatrix consoleutf16
```

生成字素与规范化数据使用 [Unicode 15.1 数据归档](https://www.unicode.org/Public/zipped/15.1.0/UCD.zip)。[生成器](../stdlib/generate/unicode_regex.py)先核对归档摘要。普通构建直接使用随源码提供的表，无需下载。字素测试包含 1,187 个 [Unicode 分割规则](https://www.unicode.org/reports/tr29/tr29-43.html)向量。可另行指定归档中的 `NormalizationTest.txt`，验证 19,074 组 [Unicode 规范化](https://www.unicode.org/reports/tr15/)向量。

```sh
python3 -B stdlib/generate.py --check --unicode --ucd /path/to/UCD.zip
KGO_UNICODE_NORMALIZATION_TEST=/path/to/NormalizationTest.txt \
  GOTOOLCHAIN=local go -C rt test -count=1 ./internal/regexvm
```

## 如何验证

**声明清单**使用 K2 的 Kotlin PSI 解析本地标准库源码和本项目的声明。可从 [Maven Central](https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/2.5.0/kotlin-stdlib-2.5.0-sources.jar) 获取对照源码归档。

```sh
./kgo inventory /path/to/kotlin-stdlib-2.5.0-sources.jar
```

默认输出在 `build/stdlib`。使用 `origin.json` 确认归档和编译器。此次对照归档的 SHA-256 为 `8e6c2a82c7f257186b72a5272d8ecd288008cdb97e86e51592b7b2bc0648464a`。

| 文件 | 用途 |
| --- | --- |
| declarations.tsv | 参考源码和 Go 目标的声明、参数名、类型、默认值及修饰符 |
| inventory.tsv | 按包汇总接收者、名称与参数类型的形状匹配 |
| unmatched.tsv | 保留每个未匹配的原始声明 |
| review.tsv | 提示相近名字、类型别名、泛型参数名和构造器形式差异 |
| details.tsv | 在形状匹配中进一步检查具名参数、修饰符、结果、默认值和声明位置 |

声明检查没有执行函数，也没有证明返回类型、默认值、继承、泛型约束、二进制兼容性或副作用相同。匹配可能来自可选平台注解。没有直接匹配的函数可能由继承、类型别名、内联工厂或编译器生成。跨平台公共源码也会带上其他目标的可选注解。

**调用点编译**使用[调用生成器](stdlib/call_sites.py)核对具体的调用写法，覆盖具名参数、类型实参、投影、扩展函数、协程受限接收者、构造函数和属性。使用 Kotlin 2.5.0 源码及该版本的参考编译器。

```sh
./kgo inventory /path/to/kotlin-stdlib-2.5.0-sources.jar \
  --compile-calls --batch-size 435 --jobs 2 --vet --out build/stdlib
```

[编译检查](stdlib/call_check.py)将同一个 Kotlin 文件交给两端。JVM 端确认每个调用函数出现在类文件中，Go 端额外生成符号引用，逐一确认这些函数可供 Go 编译器使用。每批都要完整通过，开启 `--vet` 后静态检查也会影响结果。`call-index.tsv` 列出原始声明、生成文件行号和不生成调用的原因。`calls.json` 记录各阶段状态及输入摘要，`calls/group-*/` 保留源码和诊断。

以固定版本生成的每个样例都使用一种具体的类型组合。类型声明、注解使用、其他平台的 API、已禁用的重载、契约 DSL、抽象构造器和继承的受保护成员单独列出。编译通过可以发现并排除一批签名和代码生成问题，仍需用运行结果核对语义。相同调用在两端也可能选中不同的重载。

`review-evidence.tsv` 把每条形状差异关联到上面的编译结果。可以依次检查 `status`、`batch`、`line` 和 `candidate`。`compiled` 仅表示该写法已经通过两端编译，仍要检查是否依靠了其他可见的重载。

**执行调用样例**使用相同的函数和固定输入。载入锁定的参考标准库后编译为独立 JVM 程序，并把同一份 Kotlin 源文件编译成本机程序。[生成器](stdlib/sample_values.py)会构造接收者、回调和可变目标。[运行器](stdlib/sample_check.py)检查每次调用的唯一结果标记，任一侧编译失败、异常终止、输出不完整、比较失败或 vet 报错都会使验证失败。

```sh
./kgo inventory /path/to/kotlin-stdlib-2.5.0-sources.jar \
  --execute-calls --execute-defaults --race --vet --batch-size 360 --jobs 2
```

- `sample-index.tsv` 按照声明编号列出来源、样例位置和未运行原因。`samples/group-*/Main.kt` 是实际执行的源码，旁边保存两端的输出。`samples.json` 中的 `samples` 是计划数，`executed` 要求两端都交回完整记录，`matched` 要求按规则比较通过。
- 返回值和异常类型分别记录。可变参数还会检查部分调用后的内容。无序容器按内容比较。随机选择检查成员资格，随机排列检查元素及重复次数。UUID 生成检查版本、变体和往返解析。对象标识和栈帧只比较与平台无关的性质。惰性序列限制观察长度。完整规则以生成的 Kotlin 代码为准。
- 默认按输出精确比较。对于指定的数学函数，允许两个同号、非零、有限的 Float 或 Double 结果相差一个相邻可表示值。报告将 `one-ulp` 与 `exact` 分列并保留双方原值。符号零、无穷、异常和离散操作仍然精确比较。
- `--execute-defaults` 在 `defaults/` 下生成独立的索引和报告。每个有默认值的参数都会单独省略一次，有多个可选参数时还会一起省略。`sourceId` 指向原声明，`omitted` 记录本次省略的参数。多个样例可能对应同一个 API。
- `separateFixture` 列出单独测试的调用。随机源的无界 `nextInt()`、`nextLong()`、`nextBoolean()` 和单调时钟的描述字符串由[平台值示例](tests/compat/platformvalues/Main.kt)执行，只检查同一进程内的性质。`KProperty2.get` 和 `KMutableProperty2.set` 用[双接收者互操作示例](tests/fixtures/propertybridge)测试，Go 提供两个接收者的属性访问器，Kotlin 读写后再由 Go 核对存储。这六项不计入批量输出比较。
- 每个样例只代表特定类型和输入。测试不会把另一个平台的控制台、时钟或对象地址作为 Kotlin 通用契约。完整的语义验证还依赖下面的断言和差分测试。

**类型与实例判断**使用[类型验证器](stdlib/type_check.py)从同一份 PSI 清单提取类、接口、枚举、对象和注解。两端接收相同的 [Kotlin 测试程序](stdlib/type_examples.kt)。每个类令牌会在一组固定的对象上运行 `isInstance`，并检查名称、可空性、类型实参数量和星投影。`Nothing` 只使用类字面量，因为它无法作为具体化类型实参。

```sh
./kgo inventory /path/to/kotlin-stdlib-2.5.0-sources.jar --execute-types --race --vet
```

- `types/type-index.tsv` 给出每个声明的位置和检查方式。选择加入标记通过注解用法检查。其他平台专有注解与 Kotlin 2.5 禁止引用的声明单独列出。
- `types/types.json` 保留两端原始值。`jvm-alias` 只接受明确列出的 JVM 别名对，例如 Kotlin 的 `ArrayList` 与 JVM 的 `java.util.ArrayList`，类型参数和所有实例判断仍需相同。
- `types/samples/group-*/` 保留源码与输出。输出中的数字集合是命中的输入位置。输入有限，不能据此推导任意用户类和任意类型参数都能成功转换。

**JVM 差分**把同一份源程序分别交给 Kotlin/JVM 编译器和 Kotlin/Go。两个程序都需要成功退出并输出相同内容。程序还可以自行断言异常、引用关系和取消状态。报告保留每项的源文件及输出摘要、SDK、K2、参考库、选项和失败阶段。输出行数用来度量观测量，不能换算成 API 覆盖率。

```sh
./kgo conformance --race --vet collections flowtimer arrayidentity dispatcher
./kgo conformance --generated --race --vet --jobs 2 --cache-batches 16 --report build/stdlib/cases.json
```

[生成用例](tests/generated_cases.py) 覆盖基本类型数组、对象数组、不同静态接收者、整数宽度、混合计算、零、无穷和 NaN。默认每个用例各自构建和执行。`--batch-size 8` 可把多个单文件用例放入同一临时模块的不同包，分别在 JVM 与 Go 侧调用，并按用例拆分标准输出。批量模式重命名各用例的入口，原始文件保持不变。涉及全局状态或进程生命周期时应保留独立构建模式。默认使用激活的引擎提供的 JVM 参考 JAR。显式指定 `--jvm-lib` 可为特定新 API 选择更新的参考编译器，报告会保留两个版本信息。涉及 KotlinVersion.CURRENT 的用例应使用同版本参考。

**上游断言**使用 [Kotlin 公共测试复跑工具](tests/upstream/README.md)。它通过 PSI 展开继承的测试方法，记录忽略项、来源、输入摘要和每次执行的结果。可以从本地上游检出运行。显式添加 `--fetch` 可以填充固定版本的输入缓存。

```sh
./kgo upstream --fetch --list
./kgo upstream --race --vet --report build/stdlib/upstream.json
```

**工具链与运行时**另行检查构建、缓存、Go 调用约定、循环包合并和竞争条件。

```sh
KGO_TEST_RACE=1 ./kgo check
GOTOOLCHAIN=local go -C rt test -race -count=2 ./...
GOTOOLCHAIN=local go -C rt vet ./...
python3 -B stdlib/generate.py --check --unicode
```

Unicode 表生成需要 Python 3.13 的 Unicode 15.1.0 数据和 gofmt。普通编译直接使用已提交的表。去掉 `--unicode` 可单独检查其他生成器，去掉 `--check` 会把重新生成的差异更新到源文件。

### 长时间运行测试

`conformance` 和 `upstream` 都支持 `--cache-batches N`。默认值 0 沿用 Go 的普通缓存。正整数表示每处理 N 个编译批次就结束这一组工作进程，清理这次命令创建的临时 `GOCACHE` 和 `KGO_CACHE`，再用新目录处理下一组。原有缓存不受影响。减少该数值会降低临时磁盘使用量，也会增加重复编译。`--batch-size` 指同一编译单元中的程序数，两项参数互相独立。

```sh
./kgo conformance --generated --race --vet --jobs 2 --cache-batches 18 --timeout 720
./kgo upstream --race --vet --jobs 2 --cache-batches 12 --timeout 600
```

在生成对照报告前，`conformance`、`upstream` 和 `inventory` 的执行检查会复核 K2 驱动和 Go 运行时摘要。前后不一致时，本次验证会报错。`engineSha256` 与 `runtimeSha256` 分别对应引擎 JAR 和运行时源码。上游测试报告使用 `compiler_sha256` 与 `runtime_sha256`。运行时摘要包含模块文件以及非测试 Go 文件的相对路径和内容。

## 尚需注意

本分支仍处于移植验证阶段。完整 JVM 反射、Java 类库、其他目标的外部导出语义及 Java Pattern 的所有语法和匹配细节不在已验证能力内。JVM、JS、Native 相关的可选注解用于共享源码兼容，不能产生相应平台的产物。Kotlin/Go 支持自身的 Volatile 属性访问，不会提供 JVM 监视器或 Kotlin/Native 的线程局部存储。

Unicode 数据版本、正则匹配、平台相关栈文本和未定义迭代顺序可能不同。Go 标准库的投影受签名可表示性限制。编译器尚未支持所有 Kotlin 语言结构，特别是任意泛型虚方法、所有反射调用、任意外部包签名和跨 vendor 挂载点的 Kotlin 依赖环。遇到新差异时，在 [compat](tests/compat) 中放一个独立的 `Main.kt`，同时运行两端，并以可重复的行为测试跟踪修复。
