# MixGo 与 AmiGo

## 职责边界

MixGo 负责加载 AmiGo。每个 AmiGo 是一个独立程序。宿主按显式列表调用所有 AmiGo，接收零到多个带源码位置的 AST。宿主从 AST 读取包名和导入，因此只含其他语言源码的目录也能进入 Go 构建图。它不枚举源语言，不解析 AmiGo 的工程，不启动某种语言专用的编译器，也不为任何一种语言配置运行时。

调用需要早于 Go 确定包图。挂在 cmd/compile 上的部分只负责把 AST 交给内部语法树入口。如果所有回调都等到逐包编译才执行，只有外语文件的包可能已经被排除，新增导入也来不及加入依赖图。为此，注册表和调用放在同一版本组件中的 cmd/go 入口，cmd/compile 和 vet 复用同一批编译单元。一次 go build 中每个 AmiGo 只执行一次。

## 注册

新清单使用 `amigo.json`。Kotlin AmiGo 的程序名是 `amigo-kotlin`，注册 ID 继续使用 `kotlin.go`。Formula AmiGo 的注册 ID 仍为 `formula`。消息、IR 和目录快照均沿用 v1。

```json
{
  "protocol": 1,
  "id": "formula",
  "executable": "amigo.py",
  "metadata": {
    "extensions": ["formula"],
    "capabilities": ["ami:stable:1.0"]
  }
}
```

上面是仅声明基础能力的最小示例。[完整清单](../amigos/formula/amigo.json) 同时发布了 go.exports 两个版本与查询入口。扩展名和能力的规则见 [AmiGo 直接通信](../amigos/peer/README.md)。

将清单绝对路径加入 MIXGO_AMIGOS。多个路径按宿主系统的路径分隔符连接，macOS 和 Linux 上是冒号。相对可执行文件以清单目录为基准。空列表保留原生流程。宿主不会自动从项目目录加载程序。注册的本地程序具有调用方的操作系统权限。

```sh
(
  . build/kgo/activate
  export MIXGO_AMIGOS="$PWD/amigos/formula/amigo.json:$PWD/build/frontend/amigo.json"
  MIXGO_TRACE=1 "$MIXGO_SDK/bin/go" -C examples/duet run .
)
```

这个例子里的 [Score](../examples/duet/score.formula) 调用 [Base](../examples/duet/Base.kt)。两份 AST 独立产生，最后由 Go 统一解析和类型检查。注册顺序可以互换。

### AmiGo 的直接通信

每个 AmiGo 都会拿到相同的公开目录，包括自身与其他注册项、实际 Go 工具链版本和 MixGo 版本。入口是每个回调私有的 `scratch/context.json`。MixGo 仅读取并转交公开元数据。[AmiGo 服务规则](../amigos/peer/README.md) 在独立目录中发布。Kotlin/Go 和 Formula AmiGo 直接交换声明，MixGo 不参与。

## 回调与返回值

1. 每个 AmiGo 从 stdin 收到一条请求，含自身 ID、协议和 IR 版本、目标 SDK、模块根目录、构建参数、能力和独立临时目录。
2. AmiGo 自行决定处理哪些输入。没有匹配的输入就返回空数组。成功时 stdout 写一条响应，stderr 写诊断。AST 正文写入独立临时目录。
3. 每个返回单元只有逻辑路径、正文文件名、SHA-256 和可选的替换来源。正文使用[版本化 IR](https://github.com/IceCream-QAQ/MixGo/blob/d4aa08535b6b0ba3de4b9f6757394a28cca39935/protocol/README.md)。协议不传递 Go 内部结构、反射布局、token 编号或运行时对象。JVM 与独立示例都可以直接产生这种 IR。
4. 宿主检查身份、版本、能力、路径、摘要和结构。注册 ID、虚拟路径、替换来源冲突，或同目录包名冲突都会使本次构建失败。所有 AmiGo 成功后一次性公布虚拟文件。不同单元内的声明冲突由 Go 类型检查报告。

默认只允许新增 AST。既有手写 Go 文件参与循环合并时，旧文件和重组后的声明不能同时编译。[Kotlin/Go 的清单](amigo.json) 显式启用 allowReplace。每一份替换必须跟随一个以原文件为来源的 AST，并且不能重复占用同一个源文件。替换仅在此次构建生效，协议未开放任意删除、写文件或修改 go.mod 的接口。

## 哪些组件一起升级

| 变化 | 发布范围 |
| --- | --- |
| SDK 发生变化 | 该 SDK 和宿主平台的 [MixGo](https://github.com/IceCream-QAQ/MixGo/blob/d4aa08535b6b0ba3de4b9f6757394a28cca39935/README.md)，含 driver、compile、vet |
| AmiGo 间服务或传输变化 | 服务的发布方和使用方自行升级，保留既有上下文和 AST 契约时无需重发 MixGo |
| 新增来源语言 | 新的注册清单和 AmiGo。现有 IR 能表达的操作无需改宿主 |
| Kotlin 类型投影、包循环算法或项目运行时配置变化 | [Kotlin AmiGo 与客户端](planner/main.go) |
| K2 API 变化 | 对应的 JVM 编译器和库。2.4.21 与 2.5.0 有独立依赖锁和兼容源集 |
| IR 真正增加语义 | 新能力或新格式。旧宿主对不支持的请求须明确失败 |

Go SDK 的源文件 API 只在转换器或各 AmiGo 实现里使用。Kotlin AmiGo 使用公开的 go/parser 和 go/types 处理自己的循环包。建议用能读取目标工程最新源语法的 SDK 构建它一次，随后在多个目标版本中复用。交叉实验使用 1.27.5 构建同一个 AmiGo。Kotlin/Go 客户端通过临时 -modfile 便利地引入本地运行时。直接调用 SDK 时由工程自行声明所需依赖，纯注册协议不包含这项职责。

## 可复测的验证范围

`./kgo matrix --sdk /path/to/go1.26.5 --sdk /path/to/go1.27.0 --sdk /path/to/go1.27.5 --evidence hashes.json` 先为每个 SDK 调用外部 `go tool mixgo host`，然后固定参与测试的二进制。先按[构建说明](../README.md)准备两版引擎和 Kotlin AmiGo。

- 对每个组合直接调用 SDK 的 go 命令，跑独立注入的 duet、交换签名的 peer、带循环的 arena、结构化并发示例 structured 及混编测试 kotlintests。检查二进制版本、构建路径、运行输出、测试发现和过滤、缓存命中、覆盖率和 vet。
- 运行前后对实际参与的可执行文件、注册清单、脚本及 JVM 依赖做摘要对比。检查 MixGo 及协议源码和工具二进制是否有语言专用标识。
- [注册器异常测试](tests/verify_registry.py) 包含无注册、空响应、单独的 Formula AmiGo、失败返回、重复 ID、版本及能力不匹配、旧格式、非法目标、无权限替换和文件冲突。

[十个 AmiGo 的联合构建](tests/verify_discovery.py) 包含两个正式示例和八个独立注册的常量生成器，验证共享后缀、空数组、两种注册顺序和单次服务查询。

v1 合并的是独立完成的 AST。已有 go.exports 只读声明发现，覆盖标量签名。MixGo 0.4.0 支持由调用方显式授权的多个模块根目录。Kotlin/Go 在客户端选择模块，由 Kotlin AmiGo 生成并链接声明，详见[模块与依赖](MODULES.md)。当前未做任意语言之间的联合类型推断或跨 AmiGo 的统一消环。尚未承诺不同 SDK 的所有语言特性都能通过同一版 IR。


## 从 0.2.0 迁移

| 用途 | 新名称 | 兼容入口 |
| --- | --- | --- |
| 注册清单列表 | `MIXGO_AMIGOS` | `MIXGO_PROVIDERS` 和 `GO_AST_PROVIDERS` |
| 客户端附加清单 | `KGO_EXTRA_AMIGOS` | `KGO_EXTRA_PROVIDERS` |
| 单独重建扩展 | `./kgo bootstrap --amigo-only` | `--provider-only` |
| 公开目录 | `amigos` 和 `Context.AmiGos` | `providers` 和 `Context.Providers` |

显式设置新变量优先，空字符串也有效。旧版宿主继续读取自己的旧变量。旧版清单可以使用原文件名，引用本仓库示例路径的脚本需改用 `amigos/formula/amigo.json`。

## 规模与开销

公开目录随回调传递，MixGo 按注册顺序启动全部扩展。Kotlin AmiGo 只在对方提供 go.exports 查询入口并且能力协商成功时才发起签名查询。不能只根据后缀跳过一个扩展，某些生成器根本没有对应源文件。

```sh
(
  . build/kgo/activate
  python3 toolchain/tests/bench_amigos.py
)
```

[本地基准](tests/bench_amigos.py) 比较同一个工程的三种配置。one 只注册 Kotlin AmiGo，idle 再启动九个返回空结果的 Python 进程，emit 则让这九个进程各提供一个常量。预热后交错测量各九次 go build，要求命中 K2 缓存，输出中位数和每次耗时。这个结果反映本机进程启动与构建成本，不代表所有语言的编译速度。
