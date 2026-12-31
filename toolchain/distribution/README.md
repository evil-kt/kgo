# Kotlin AmiGo

每个引擎目录包含同版的 `gokotlin-compiler.jar` 和 `kmr-k2.jar`。KMR 使用官方 Kotlin 编译器处理 FIR 和 IR。版本和源码摘要保存在 `kmr/sources.json`。使用时无需 KMR 源码目录或 Gradle。

0.5.0 提供间接类型声明、结构化接口与具名函数的 lambda 适配。激活后可运行 `go -C examples/interop run .`。多模块构建需要 MixGo 0.4.0。诊断功能需要同版运行时。手动配置 `replace` 的项目应将 `github.com/evil-kt/kgo/rt` 指向本包的 `rt`。单模块仍可使用 MixGo 0.3.0。

这是 Kotlin/Go 在 Go 构建链中的语言扩展。解压后在当前目录执行以下命令。准备 JDK 25、完整 Go SDK，以及与该 SDK 版本和机器架构匹配的独立 MixGo 宿主。三个组件可以放在不同目录。无需 Gradle。

```sh
export JAVA_HOME=/path/to/jdk-25
export MIXGO_SDK=/path/to/go1.27.5
export PATH="$MIXGO_SDK/bin:$JAVA_HOME/bin:$PATH"
MIXGO_HOME=$(go run github.com/IceCream-QAQ/MixGo/cmd/mixgo@v0.0.0-20261222052909-d4aa08535b6b host)
export MIXGO_HOME
export KGO_HOME="$PWD"
shasum -a 256 -c SHA256SUMS
```

已预先构建宿主时，可以直接将 `MIXGO_HOME` 设为 `go tool mixgo host` 的输出目录。离线包已带上校验过的 JVM 依赖。对精简包，先按随包的清单准备依赖。以下两条命令任选一条。

```sh
python3 tools/kgo_libs.py --fetch
python3 tools/kgo_libs.py --jars /path/to/verified-jars
```

```sh
"$KGO_HOME/bin/kgo" -C "$KGO_HOME/examples/pipeline" run .
"$KGO_HOME/bin/kgo" -C "$KGO_HOME/examples/pipeline" test ./...
"$KGO_HOME/bin/kgo" -C "$KGO_HOME/examples/kotlintests" test -v ./...
```

示例会输出 `blue=12, red=8`。Go 入口调用 Kotlin。Flow 将输入切成多批，每批的子任务从 Go 标准库读取字符串和数字转换结果，全部完成后才进入下一批。

[批处理测试](../../examples/pipeline/main_test.go)还展示了 `count, report, err := stats.SummarizeBatches(lines, 32)` 的调用方式。窗口控制每批最多创建的子任务数。任一批解析失败，Go 会收到错误和零值，不会收到先前各批的部分汇总。

另一个示例演示 Go 调用 Kotlin 的挂起函数，传递 `context.Context` 并等待取消清理。它会输出 `total 21` 和 `cleanup complete`。

```sh
"$KGO_HOME/bin/kgo" -C "$KGO_HOME/examples/structured" run .
"$KGO_HOME/bin/kgo" -C "$KGO_HOME/examples/structured" test -race -count=3 ./...
```

[请求示例](../../examples/requests/Main.kt) 在进程内测试 Go HTTP 路由，调用 Kotlin Flow 统计数字，响应由 Go 编码成 JSON。第二次发送不完整的 JSON，验证错误处理。示例不需要监听端口。

```sh
"$KGO_HOME/bin/kgo" -C "$KGO_HOME/examples/requests" run .
```

使用 `gokotlin.http` 等扩展时，Kotlin AmiGo 会运行随包提供的 `bin/kgo-bind` 读取所选 SDK 的 Go 类型。解压时请保留它的执行权限。扩展的绑定在独立临时模块中生成，无需下载额外的 Go 包。

## 多模块与原生类型

```sh
"$KGO_HOME/bin/kgo" -C "$KGO_HOME/examples/modules/app" mod tidy -diff
"$KGO_HOME/bin/kgo" -C "$KGO_HOME/examples/modules/app" run .
"$KGO_HOME/bin/kgo" -C "$KGO_HOME/examples/projection" test -race .
```

[多模块示例](../../examples/modules) 同时包含 Kotlin 和 Go 客户端，输出 `Kotlin 42, Go 42`。
[投影示例](../../examples/projection/Native.kt) 使用 `github.com/google/uuid v1.6.0`，首次使用需要 Go 模块缓存中的依赖或访问 Go 代理。离线包提供的是编译器依赖，不包含第三方应用库。

[依赖与模块](../MODULES.md) · [类型投影和 IDE 声明](../PROJECTION.md)

## 在普通 Go module 中使用

```sh
(
  . "$KGO_HOME/activate"
  cd /path/to/your/module
  go build .
  go test ./...
  go vet ./...
)
```

激活脚本把配套客户端放在 PATH 的首位。没有显式运行时依赖时，客户端在临时模块文件或工作区中挂载运行时，命令结束后清理。需要直接调用 SDK 的项目应在自己的 `go.mod` 中指向随包提供的运行时。这里的版本用于本地替换，路径在不同机器上可能不同。

```sh
(
  . "$KGO_HOME/activate"
  cd /path/to/your/module
  "$MIXGO_SDK/bin/go" mod edit -require=github.com/evil-kt/kgo/rt@v0.0.0
  "$MIXGO_SDK/bin/go" mod edit "-replace=github.com/evil-kt/kgo/rt=$KGO_HOME/rt"
  "$MIXGO_SDK/bin/go" build .
)
```

`ENGINE` 记录默认 K2 版本，可选版本见 `manifest.json`。切换时在激活前设置 `KGO_USE_ENGINE`。如有其他受信任的 AmiGo，在激活前把绝对清单路径写到 `KGO_EXTRA_AMIGOS`，使用系统路径分隔符连接。AmiGo 按本机普通进程的权限运行。

`rt/` 内保留本分支的 Go 模块、许可证及 Unicode 通知。JDK、Go SDK 和 MixGo 宿主均需独立安装。请保留 [项目通知](../../NOTICE)、[第三方说明](../../THIRD_PARTY.md) 与运行时的相关文件。


## 编译 Kotlin 测试

使用提供 `test-units-v1` 的 MixGo。测试可以放入 `_test.kt`。声明 `kotlin.test.Test` 的 Kotlin 文件也会被整份识别为测试文件，请把生产声明留在其他文件中。测试函数可用 `runBlocking` 运行挂起逻辑，`@BeforeTest`、`@AfterTest` 与 `@Ignore` 由 Kotlin AmiGo 处理。`go test -run` 根据生成的 Go 测试名过滤，`go test -list .` 可以列出名称。`-cover` 统计降级后的 Go 语句，覆盖率报告中的虚拟文件名不对应原始 Kotlin 行号。
