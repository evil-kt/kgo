# kgo 的维护范围与上游历史

kgo 从 CaspianVahagn 的 [gokotlin 0.12.0-alpha](https://github.com/CaspianVahagn/gokotlin/tree/a46fe607bed82678004a56287036fe12f9c26b4d) 分叉。原始提交 `a46fe607bed82678004a56287036fe12f9c26b4d` 是 `master` 的祖先。作者、提交信息、父提交和对象 ID 均保留。

## 现在维护什么

| 范围 | 当前入口 |
| --- | --- |
| K2 前端、IR 和 Go 后端 | [compiler](../compiler) |
| Go 声明投影和 Kotlin 桩生成 | [bind](../bind) 与 [StubGen.kt](../compiler/kgo/src/main/kotlin/StubGen.kt) |
| 客户端、模块选择和 AST 生成 | [toolchain/planner](../toolchain/planner) |
| Kotlin 标准库和协程 | [stdlib](../stdlib) 与 [rt](../rt) |
| AmiGo 之间的服务协商 | [amigos/peer](../amigos/peer) |
| 测试 | [toolchain/tests](../toolchain/tests) 和保留的 [golden 输入](../tests/golden) |
| 反射元数据 | [KModuleMetadata 设计稿](design/kmodule-metadata/README.md)，尚未默认启用 |

MixGo 独立维护。根模块通过 `go.mod` 同时固定 `cmd/mixgo` 工具以及 `protocol`、`goform` 的版本。升级时在仓库根目录执行 `go get -tool github.com/IceCream-QAQ/MixGo/cmd/mixgo@<提交或版本>`，审查 `go.mod` 与 `go.sum`，再重新运行 `./kgo bootstrap`、`./kgo check` 和跨版本矩阵。

[从 gokotlin 方言迁移到 Kotlin/Go](dialect-audit.md)说明了数字和文本语义、Go 入口检查、已移除的旧工具及快照复验方式。

## 模块路径

| 原路径或用途 | 当前 Go 导入路径 |
| --- | --- |
| Go 绑定器 | `github.com/evil-kt/kgo/bind` |
| 构建客户端 | `github.com/evil-kt/kgo/toolchain/planner` |
| AmiGo 通信库 | `github.com/evil-kt/kgo/amigos/peer` |
| Go 运行时 | `github.com/evil-kt/kgo/rt` |
| 宿主协议和 AST 转换 | `github.com/IceCream-QAQ/MixGo/protocol` 和 `github.com/IceCream-QAQ/MixGo/goform` |

前三者属于同一个[根模块](../go.mod)。[运行时](../rt/go.mod)单独成模块，业务项目无需引入编译器的全部构建依赖。激活后客户端会在临时模块文件里挂载同版运行时。`v0.0.0` 仅作为本地 `replace` 的占位版本。

从原型迁移时，请同步更换手工声明的运行时依赖、Go 导入和显式 `replace`，再重新构建 Kotlin 代码。原来的 `gokotlin.*` Kotlin 包、编译器内部命名和特定的文件格式标识保留，避免破坏已有 Kotlin 源码。

## 从干净检出验证

```sh
go mod download
go -C bind/testdata/gomod mod download
go test ./...
go vet ./...
go -C rt test ./...
go -C rt vet ./...
```

绑定器的测试模块独立声明了 `github.com/google/uuid`。若要在断网后运行 `go mod tidy -diff`，需在联网时先执行一次，以缓存间接依赖的测试库。根模块使用 `ignore` 排除构建输出、文档和测试夹具，避免在 `go list ./...` 时将 `build/sdk` 内 SDK 自带的测试程序当成项目包。编译器与运行时的联合测试见[构建说明](../README.md#从源码构建)。

## 如何找回旧工作流

旧版基于 Gradle 的 CLI、源码导出、Gradle 插件、IntelliJ 插件、发布流水线、生成站点、历史工单和旧项目文档保留在 Git 历史。它们的发布、CI 和插件安装流程不随 kgo 启用。旧启动器中仍由当前编译器调用的桩生成器与 JSON 工具已经移到 `compiler/kgo`。旧 IntelliJ 插件依赖原工程结构，不作为 kgo 的受支持插件发布。

```sh
git show gokotlin/v0.12.0-alpha:README.md
git worktree add --detach ../gokotlin-original gokotlin/v0.12.0-alpha
git log --oneline gokotlin/archive-master
git tag -l 'gokotlin/*'
```

上游原标签在 `gokotlin/` 下保留，避免被 Go 模块服务当成本项目的发行版本。另有两个导入时的快照标签。

- `gokotlin/archive-master` 保存导入时的上游主线，其中包含分叉之后的新提交。没有将这些未经本项目验证的更改合入 kgo。
- `gokotlin/archive-gh-pages` 保存独立的文档站点历史，不启用 GitHub Pages 发布流程。

本项目的许可证、修改说明和第三方归属见 [LICENSE](../LICENSE)、[NOTICE](../NOTICE) 和 [THIRD_PARTY.md](../THIRD_PARTY.md)。
