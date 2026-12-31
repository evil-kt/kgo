# kgo · Kotlin/Go

<!-- SPDX-License-Identifier: Apache-2.0 -->

kgo 让同一个 Go 项目中的 `.kt` 和 `.go` 文件互相调用，编译成原生程序。Kotlin AmiGo 处理 Kotlin 语义、Go 类型投影、模块依赖和运行时。独立的 [MixGo](https://github.com/IceCream-QAQ/MixGo) 在本机 SDK 上构建宿主，接收 AST 并参与 Go 构建。应用运行时无需 JVM。

**实验性版本 0.5.0。** 当前验证平台为 macOS ARM64，支持完整的 Go 1.26.5、1.27.0、1.27.5 SDK 和 K2 2.5.0、2.4.21。构建编译器需 JDK 25、Python 3.9+ 和 Go。首次执行会下载 [go.mod](go.mod) 锁定的依赖和校验过的 Maven JAR。

```sh
git clone git@github.com:evil-kt/kgo.git
cd kgo
./kgo bootstrap --fetch
./kgo -C examples/interop run .
./kgo -C examples/interop test ./...
```

[示例](examples/interop/Main.kt)让同一个 Go 泛型函数分别接收 Go 对象和 Kotlin 对象，输出 `Hello, Ada` 和 `KOTLIN`。应用工程沿用 `go.mod`，无需 Gradle。下面的[命令行用法](#直接运行)说明如何激活客户端后直接使用 `go build`。

kgo 贡献者基于 [gokotlin 0.12.0-alpha](https://github.com/CaspianVahagn/gokotlin/tree/a46fe607bed82678004a56287036fe12f9c26b4d) 修改了本文档和项目源码。保留原始提交、[Apache 2.0 许可](LICENSE)、[项目通知](NOTICE)和[第三方来源](THIRD_PARTY.md)。旧构建工具、历史文档、IDE 插件和模块路径迁移见[维护范围](docs/maintenance.md)。

命令行与 IDE 通过 [KMR 的原生 K2 驱动](compiler/kmr/README.md)共用官方 Kotlin 编译器。一次请求在同一会话中读取 FIR 并交付通过 Go 检查的 IR。kgo 固定并携带 KMR 宿主源码，应用工程不需要安装 KMR、Gradle 或 IDE。

[十项平台差异与决策记录](docs/adr/0056-kotlin-go-diagnostics.md)列出三项诊断修复和七项保留行为。`./kgo diagnostics --list` 查看清单，`./kgo diagnostics --race --vet` 逐项验证 Go 行为。使用对应版本的 `--js-stdlib /path/to/kotlin-stdlib-js-2.5.0.klib` 可加入 JVM 和 JS 对照。

## 项目内使用

Go 工程可以把 [cmd/kgo](cmd/kgo/main.go) 声明为工具。在工作区中引用本地源码时，先从应用目录执行下列命令。将 `../kgo` 改成实际检出位置。

```sh
go mod edit -replace=github.com/evil-kt/kgo=../kgo
go mod edit -require=github.com/evil-kt/kgo@v0.0.0 -tool=github.com/evil-kt/kgo/cmd/kgo
go tool kgo run .
go tool kgo test ./...
```

需要 Go SDK 源码、Python 3.9+ 和 JDK 25。该入口根据所选 Go 模块确定编译器源码，按 SDK、K2 和源码内容在用户缓存中组装，再调用与 `./kgo` 相同的客户端。无须手动激活或在业务目录运行 Gradle。首次构建可以下载锁定并校验摘要的 Maven 依赖。离线构建应提前缓存 Go 依赖并用 `KGO_JARS` 指定本地 JAR 目录。远端模块需要选择一个实际包含 `cmd/kgo` 的版本，并能取得同版本的嵌套模块 `rt`。原来的 MixGo 注册方式仍然有效。

[Gin 与 Fiber 点单服务](examples/web/README.md)共用一份 Kotlin 菜单、内存订单队列和内嵌页面。运行 `./kgo -C examples/web/gin run .` 后打开[本机点单台](http://127.0.0.1:8091/)，可在浏览器中完成点单、制作和取餐。

## 模块和类型投影

Kotlin AmiGo 0.5.0 沿公开签名补全跨包类型和别名，识别值、指针各自满足的 Go 接口。调用方可直接把 Kotlin lambda 传给 Go 具名函数参数。[混编示例](examples/interop/Main.kt)用同一个 Go 匿名接口接收 Go 指针和 Kotlin 对象。

Go 切片投影为 [`GoSlice<T>`](toolchain/PROJECTION.md#原生切片)。读操作可以直接使用 Kotlin `List`，下标写入保留 Go 的共享存储。`go kgobind` 和编译器使用同一份声明。升级时请同步更新运行时。

Kotlin/Go 使用 `go.mod` 作为 Kotlin 编译边界。[多模块示例](examples/modules) 的两个入口调用同一个 Kotlin 库，输出 `Kotlin 42, Go 42`。库里两个包相互调用，各自的 `internal` 成员对应用隐藏。MixGo 0.4.0 支持在一次构建中显式授权多个模块目录。

```sh
./kgo -C examples/modules/app mod tidy -diff
./kgo -C examples/modules/app run .
GOWORK=auto ./kgo -C examples/modules test ./app/... ./scores/...
./kgo -C examples/projection test -race -v .
./kgo -C examples/slices run .
./kgo -C examples/interop run .
```

[依赖与缓存](toolchain/MODULES.md)介绍 `require`、`replace`、`go.work`、`go mod tidy` 与 vendor。只在 Kotlin 中使用的 Go 包也会参与依赖维护。首次添加第三方库时用 `go get` 指定模块和版本。

[类型投影](toolchain/PROJECTION.md)说明 `URL` 与 `URLPtr`、数值和结构体写回、切片、map、泛型以及接口实现。[示例](examples/projection/Native.kt) 将原生 `uuid.UUID` 传回 Go，保留 `io.Reader` 的部分结果和错误。它依赖 `github.com/google/uuid v1.6.0`。`go kgobind` 输出编译器使用的 Kotlin 声明，`go kgobind -model` 输出 Go 符号和源码位置。

[KModuleMetadata v1 设计稿](docs/design/kmodule-metadata/README.md)给出跨模块声明身份、类型描述、保留策略和动态调用入口的设计与验证。参考实现和测试独立于生产编译器。0.5.0 没有启用新的反射功能。

## 原生标准库与协程

默认 K2 引擎为 2.5.0，同时保留 2.4.21。Kotlin/Go 通过 [Kotlin 标准库的 Go 实现](toolchain/STDLIB.md) 和 [协程状态机](toolchain/COROUTINES.md) 生成原生程序。编译阶段使用 JDK 25，程序启动和执行不加载 JVM。当前仍是实验性移植，声明清单和行为对照分开统计。

[批处理示例](examples/pipeline/stats) 用 Kotlin 调用 Go 标准库。Flow 按窗口分批，`async` 并发解析，`awaitAll` 汇合子任务，最后用 `groupingBy` 和 `fold` 汇总。Go 可以用 `count, report, err := stats.SummarizeBatches(lines, 32)` 获取结果。[取消示例](examples/structured) 直接从 Go 调用 `suspend` 函数，验证取消传递和可挂起的 `finally`。[主循环示例](examples/mainloop) 由 Go 提供 `Dispatchers.Main` 的队列，Kotlin 在主循环与默认调度器之间切换。

[混合测试示例](examples/kotlintests) 展示 Go 和 Kotlin 如何互相调用测试辅助函数，以及如何在 `@Test` 中用 `runBlocking` 验证并发任务。两种语言的测试都由 `go test` 发现。详见[测试文件和过滤规则](toolchain/STDLIB.md#用-go-test-运行-kotlin-测试)。

[请求示例](examples/requests/Main.kt) 演示 `net/http` 与 Kotlin Flow 的组合。它用 `httptest` 发送正常和非法的 JSON，检查响应码与内容，不占用本机端口。

## 直接运行

本地已构建的工作区可以直接执行下面的命令。源码压缩包需要先按[构建步骤](#从源码构建)组装工具链。

```sh
./kgo -C examples/hello run .
./kgo -C examples/pipeline run .
./kgo -C examples/structured run .
./kgo -C examples/mainloop run .
./kgo -C examples/requests run .
./kgo -C examples/structured test -race -count=3 ./...
./kgo -C examples/kotlintests test -race -v ./...
./kgo -C examples/arena run .
./kgo -C examples/arena test -count=1 -v ./...
```

也可以激活配套的客户端，再执行 Go 命令。这个客户端管理模块选择、临时运行时挂载和 `go kgobind`。它和 MixGo 分开发版。用圆括号把作用范围限制在子 shell 内。

```sh
(
  . ./build/kgo/activate
  cd examples/arena
  go build -o ../../build/arena .
  ../../build/arena
  go test -count=1 ./...
  go vet ./...
)
```

```text
ADA@10 -> ADA@16, owner=server
```

## 一个包接入多个 AmiGo

[MixGo](https://github.com/IceCream-QAQ/MixGo/blob/d4aa08535b6b0ba3de4b9f6757394a28cca39935/README.md) 只负责注册、调用和接收 AST。注册信息来自 MIXGO_AMIGOS 指定的清单，宿主不会根据文件后缀推断语言。默认注册的 [Kotlin AmiGo](toolchain/amigo.json) 和 [Formula AmiGo](amigos/formula/amigo.json) 分别由 Go 和 Python 实现。两者可以独立工作，也可以按公开的服务约定直接查询声明。

[duet](examples/duet) 展示一条跨三个来源的调用链。Go 的 main 调用 Score，公式文件声明 `main.Score = Base() + 2`，Kotlin 的 base 返回 40。下面的命令直接使用 SDK 入口，输出 42。

```sh
(
  . build/kgo/activate
  export MIXGO_AMIGOS="$PWD/amigos/formula/amigo.json:$MIXGO_AMIGOS"
  MIXGO_TRACE=1 "$MIXGO_SDK/bin/go" -C examples/duet run .
)
```

也可以执行 `KGO_EXTRA_AMIGOS="$PWD/amigos/formula/amigo.json" ./kgo -C examples/duet run .`。原生应用运行不需要 Java。注册意味着允许执行本地程序，请只注册可信的 AmiGo。

[协议说明](https://github.com/IceCream-QAQ/MixGo/blob/d4aa08535b6b0ba3de4b9f6757394a28cca39935/protocol/README.md) · [注册与回调源码](https://github.com/IceCream-QAQ/MixGo/blob/d4aa08535b6b0ba3de4b9f6757394a28cca39935/driver/registry.go) · [独立示例实现](amigos/formula/amigo.py) · [拆分评估及测试方法](toolchain/AMIGOS.md)

## AmiGo 声明文件后缀和能力

[注册清单](toolchain/amigo.json) 使用 `metadata.extensions` 和 `metadata.capabilities`。两个字段都是字符串数组。Kotlin AmiGo 只声明已支持的 `kt`。后缀不含点，可以重叠或为空。MixGo 继续调用所有注册的 AmiGo。

```json
{
  "metadata": {
    "extensions": ["kt"],
    "capabilities": ["ami:stable:1.0"]
  }
}
```

`ami:stable:1.0` 表示理解发现规则。提供声明查询的 [Formula AmiGo](amigos/formula/amigo.json) 还发布了 `go.exports:stable:1.0`、`go.exports:stable:2.0` 及其调用入口。调用方在本地选择同通道、双方都明确支持的最高版本。详见 [匹配和兼容规则](amigos/peer/README.md)。

## AmiGo 直接交换声明

MixGo 在每次构建开始时读取一遍注册信息。在每个 AmiGo 的 `scratch/context.json` 中提供同一份公开快照，包含 Go 版本、MixGo 版本和全部注册的 AmiGo。注册清单可附带不透明的 `metadata`。具体服务的发现、协商、调用和缓存策略都由 AmiGo 负责。

[peer 示例](examples/peer) 比 duet 多了一步。Kotlin 在 K2 类型检查前向 Formula AmiGo 查询 Score 的签名，公式生成的 Score 又调用 Kotlin 的 Base。无论哪个 AmiGo 先收到 AST 回调，以下命令都输出 42。

```sh
KGO_TRACE=1 KGO_EXTRA_AMIGOS="$PWD/amigos/formula/amigo.json" ./kgo -C examples/peer run .
```

[上下文格式](https://github.com/IceCream-QAQ/MixGo/blob/d4aa08535b6b0ba3de4b9f6757394a28cca39935/protocol/README.md#invocation-context) · [独立通信规则](amigos/peer/README.md) · [AmiGo 查询端](toolchain/planner/peers.go) · [测试](toolchain/tests/verify_peers.py)

## 从源码构建

需要带源码的 Go SDK、JDK 25 和 Python 3.9+。已在 macOS arm64 测试 Go 1.26.5、1.27.0 和 1.27.5。构建使用临时 Go SDK overlay，不改动 GOROOT，不运行 Gradle，也不需要先构建旧的 gokt 启动器。

```sh
./kgo bootstrap --fetch
./kgo check
```

`--fetch` 允许从 Maven Central 获取 [默认引擎锁定的 JAR](toolchain/jars25.json) 并检查 SHA-256。离线时可用 `./kgo bootstrap --jars /path/to/jars`。重建可以直接执行 `./kgo bootstrap`。只改 Go 工具时执行 `./kgo bootstrap --go-only`。移动仓库后需再执行一次 bootstrap 以更新激活路径。

同一套 Go 工具可搭配任意已构建且协议兼容的 K2 驱动。以下命令用 1.27.5 构建一次 AmiGo，再单独增加两个宿主和 2.4.21 编译引擎。AmiGo 使用构建它的 Go 解析器。切换到更新的 Go 语言版本时，`--go-only` 会检查 AmiGo 和绑定器，并在解析器过旧时重建它们。`--activate-only` 只检查版本，不做编译。SDK 目录请替换为本机安装路径。

```sh
./kgo bootstrap --sdk "$HOME/go/go1.27.5" --fetch
./kgo bootstrap --sdk "$HOME/go/go1.26.5" --go-only
./kgo bootstrap --sdk "$HOME/go/go1.27.0" --go-only
./kgo bootstrap --engine-only --kotlin 2.4.21 --fetch
./kgo bootstrap --sdk "$HOME/go/go1.27.5" --kotlin 2.5.0 --activate-only
KGO_USE_ENGINE=2.4.21 ./kgo -C examples/arena run .
./kgo matrix --sdk "$HOME/go/go1.26.5" --sdk "$HOME/go/go1.27.0" --sdk "$HOME/go/go1.27.5"
```

`--amigo-only` 可单独重建 AmiGo。`go tool mixgo host` 可单独构建并打印当前 SDK 的宿主目录，`./kgo bootstrap` 会自动调用它。MixGo 的版本和文件摘要由 [go.mod](go.mod) 和 [go.sum](go.sum) 固定。仓库不包含 MixGo 的副本，也不要求上层目录有另一个检出。

`./kgo check` 在临时目录中跑混编、包循环、结构体写回、对象身份、缓存和 JVM 对照。第三方示例需要 Go module 缓存或能下载 github.com/google/uuid v1.6.0。运行时另用 `./kgo -C rt test ./...` 验证，其中 HTTP 测试会临时监听本机回环端口。

## 对照与打包

```sh
./kgo conformance --race --vet arrayidentity dispatchorder jobtree structured flowcontext
./kgo conformance --generated --batch-size 8 --race --vet --report build/stdlib/batched.json
./kgo conformance --generated --race --vet --report build/stdlib/isolated.json
./kgo inventory /path/to/kotlin-stdlib-2.5.0-sources.jar \
  --compile-calls --execute-calls --execute-defaults --execute-types --race --vet
./kgo upstream --coroutines --fetch --list
./kgo upstream --coroutines --race --vet --report build/stdlib/coroutines.json
./kgo upstream --coroutines --core-version 1.11.0 --fetch --race --vet --cache-batches 8 --report build/stdlib/core-1.11.json
```

[官方公共标准库复跑工具](toolchain/tests/upstream/README.md) 按 SHA-256 校验 Kotlin 2.5.0 的上游源码、平台声明和测试库。首次运行可以使用 `./kgo upstream --fetch --list` 准备输入，也可以传入本地检出的 Kotlin 源码和测试 JAR。`./kgo upstream --race --report build/stdlib/upstream.json` 会分别执行 JVM 与 Go，并记录每个用例的结果。

`inventory` 区分声明匹配、调用点编译和实际执行。`--execute-defaults` 单独验证省略参数后的行为。`--execute-types` 核对类令牌、类型参数和运行时实例判断。见[运行样例的比较规则](toolchain/STDLIB.md#如何验证)。协程测试支持 1.8.0 和 1.11.0，使用各版本的 [kotlinx.coroutines 公共测试](toolchain/tests/upstream/README.md#kotlinxcoroutines-核心库)，会在报告中单列未执行的用例。

默认每个用例独立构建。`--batch-size` 将同一批用例放入不同包，检查同一模块中的前端和包间行为。`--generated` 增加按接收者类型生成的数值、数组和遍历用例。测试报告会保留源码与实际输出的摘要。

Kotlin AmiGo 独立打包。第一条命令使用当前机器上已经构建的 Kotlin/Go 驱动，第二条命令需要两个引擎都已构建。离线包附带锁定的 JVM 编译依赖。MixGo 宿主由当前 SDK 从模块源码构建。详见[分发包使用说明](toolchain/distribution/README.md)和[第三方说明](THIRD_PARTY.md)。

```sh
./kgo bundle
./kgo bundle --engine 2.5.0 --engine 2.4.21 --offline
```

## 从一个 go.mod 开始

[最小工程](examples/hello) 只有 go.mod 和 Main.kt。可在仓库外激活工具链，再执行 `go mod init example.org/hello`，把这个文件放在模块根目录并执行 `go run .`。

```kotlin
import go.strings.toUpper

fun main() {
    val greeting = toUpper("hello")
    println("$greeting, Kotlin/Go!")
}
```

[第三方包示例](examples/uuid/Id.kt) 从 go.mod 的 require 寻找模块，Kotlin 可使用 import 别名。Go 测试调用 Kotlin 生成 ID，再调用原生 uuid.Validate 检查。

```kotlin
import go.github.com.google.uuid.newString
import go.strings.toUpper as upper

fun nextId(): String = upper(newString())
```

## 混编与写回

[arena](examples/arena) 把几种互操作放在同一条调用链上。

1. [main.go](examples/arena/main.go) 调用 Kotlin 构造函数 `NewMatch(players)`。
2. [Match.kt](examples/arena/Match.kt) 先调用同包未导出的 Go 函数 `limit`，再进入 [world.Tick](examples/arena/world/world.go)。
3. Go 调用 Kotlin 的 [rules.Step](examples/arena/rules/Step.kt)，Kotlin 反过来引用 world.Roster、world.Delta 和 Go 值接收者方法。
4. 下标、容器和属性接收者各求值一次。对 Go struct 的更新沿嵌套路径逐层复制并写回，Go 私有字段得以保留。

```kotlin
fun step(players: Roster, amount: Int): Int {
    players[1].position.x += Delta(amount)
    return players[1].position.x
}
```

[对象测试](examples/arena/arena_test.go) 覆盖空对象、共享引用、访问器、私有 setter、数据类复制和继承。普通 final class 目前生成构造函数和指向结构体的指针，公开属性通过方法访问。Go 仍能显式解引用复制结构体。open class 和接口使用接口分派。原生 Go struct 保持值类型。

## 编译器入口

| 代码 | 作用 |
| --- | --- |
| [注册器](https://github.com/IceCream-QAQ/MixGo/blob/d4aa08535b6b0ba3de4b9f6757394a28cca39935/driver/registry.go) · [注入入口](https://github.com/IceCream-QAQ/MixGo/blob/d4aa08535b6b0ba3de4b9f6757394a28cca39935/driver/inject.go) | SDK 选择 go1.x.y-mixgo，宿主逐个调用注册程序，校验结果，从 AST 推导目录、包名和导入 |
| [AmiGo](toolchain/planner/main.go) · [导入](toolchain/planner/imports.go) · [投影](toolchain/planner/structs.go) | Kotlin 侧收集模块、Go 签名和字段，生成计算属性、值类型与 GoStruct 标记 |
| [Joint.kt](compiler/kgo/src/main/kotlin/kgo/Joint.kt) · [Writeback.kt](compiler/kgo/src/main/kotlin/kgo/Writeback.kt) | 运行 K2、IR 写回和 Go 后端 |
| [Wire.kt](compiler/kgo/src/main/kotlin/kgo/Wire.kt) · [协议](https://github.com/IceCream-QAQ/MixGo/blob/d4aa08535b6b0ba3de4b9f6757394a28cca39935/protocol/contract.go) | 直接输出版本化的 IR 操作和源码位置，格式不包含 Go AST 结构体布局 |
| [循环处理](toolchain/planner/cycles.go) · [词法绑定](toolchain/planner/bind.go) | AmiGo 使用公开 API 合并含 Kotlin 依赖的环，保留原包别名和转发函数。纯 Go 环和初始化环仍报错 |
| [转换器](https://github.com/IceCream-QAQ/MixGo/blob/d4aa08535b6b0ba3de4b9f6757394a28cca39935/goform/decode.go) · [编译器入口](https://github.com/IceCream-QAQ/MixGo/blob/d4aa08535b6b0ba3de4b9f6757394a28cca39935/noder/inject.go) | 从 IR 构造语法树，进入 types2 和后续原生编译，不生成中间 Go 文本 |
| [状态机](compiler/kgo/src/main/kotlin/kgo/StateMachines.kt) · [续体执行器](rt/frame.go) | 在 Kotlin AmiGo 内生成可恢复状态，Go 运行时管理挂起、恢复和异常清理 |
| [项目客户端](toolchain/planner/runtime.go) · [模块选择](toolchain/planner/modules.go) · [依赖维护](toolchain/planner/dependencies.go) | 选择模块，配置本地运行时，为 `tidy` 和 `vendor` 提供导入声明 |
| [模块声明](compiler/kgo/src/main/kotlin/kgo/frontend/ModuleHeader.kt) · [链接](toolchain/planner/link.go) | 为每个模块独立执行 K2，将 Kotlin 声明提供给消费方 |
| [Go 类型信息](bind/internal/walk/native.go) · [声明生成](compiler/kgo/src/main/kotlin/StubGen.kt) | 根据选中的 Go 类型、方法集、别名和可比较性生成 K2 与 IDE 共用的声明 |
| [编译器缓存](toolchain/planner/cache.go) | 按编译器、AmiGo、SDK、目标、源码和投影做内容校验。命中时重新计算包图并使用 Go action 缓存 |

`KGO_TRACE=1 go build .` 可观察缓存和循环合并。`MIXGO_TRACE=1 go build .` 显示宿主调用和导入单元。`KGO_NOCACHE=1 go build .` 强制执行 K2。激活客户端后可用 `go kgobind` 输出 Kotlin 投影。

## 当前范围

- AmiGo 看到同一份原始模块，注册顺序不表示依赖关系。多个 AmiGo 输出的函数可以在 Go 类型检查阶段互调。需要在前端解析的跨语言调用可通过 go.exports 服务交换标量函数签名。还没有跨 AmiGo 的联合类型推导或统一消环机制。

- 按模块独立编译，按 Go 包选择构建目标。同一模块中匹配当前目标的 Kotlin 文件一起分析。源码模块环可以先联合推断声明，再分模块检查。支持 Kotlin 平台后缀、构建约束与项目内的源文件覆盖。详见[模块和工程输入](toolchain/MODULES.md)。合并后的包可能改变反射包路径。
- 一个目录对应一个 Kotlin 包，包名末段与本地 Go 包名相同。根目录省略 package 时作为 Go main。当前编译单元可见的 Kotlin 包名应无歧义。类型信息完整的 Go 包使用类型检查器投影，同包混编和依赖未注入符号的包使用本地声明提取。
- 局部 `var`、可写属性、切片和 map 可以参与字段复制写回。值类型没有对象身份。隐式借用真实地址时会拒绝只读值和临时对象。写回遵循浅复制规则，不保证并发原子性。对复杂泛型约束、嵌套容器转换和不可复制类型仍有[使用限制](toolchain/PROJECTION.md#适用范围)。
- 保留 Go int 调用约定。Kotlin Int 和 UInt 运算使用 32 位，Char 使用 16 位，文本长度和下标按 UTF-16 代码单元处理。从旧版迁移请先看[数字、文本和互操作变更](docs/dialect-audit.md)。标准库的验证范围、Go 表示和已知差异见[移植说明](toolchain/STDLIB.md)。
- 目前维护编译器、运行时和命令行。[上游 IntelliJ 插件](docs/maintenance.md)随旧工作流归档，kgo 的 IntelliJ PSI 集成还在验证阶段。
