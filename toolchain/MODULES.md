# Kotlin/Go 的依赖和模块

一个 `go.mod` 对应一个 Kotlin 编译单元。应用可以全用 Go 编写，库可以只含
`.kt`。两边都用普通的 `go build`、`go test`、`go run`、`go list` 和
`go vet`。项目不需要 Gradle。编译 Kotlin 时需要 JDK 25。

## 从示例开始

在源码仓库根目录运行下面的命令。安装包用户可先执行 `. ./activate`，
再把 `./kgo` 换成 `go`。

```sh
./kgo -C examples/modules/app mod tidy -diff
./kgo -C examples/modules/app run .
GOWORK=auto ./kgo -C examples/modules test ./app/... ./scores/...
```

第二条命令输出 `Kotlin 42, Go 42`。`app/go.mod` 用 `require` 和 `replace`
引用 `../scores`，工作区里的 `go.work` 列出了两个成员。`GOWORK=off`
可以单独验证不使用工作区时的构建。

`scores/score/Score.kt` 声明的是 `package demo.score`。两个入口的名称由不同信息决定。

| 调用方 | 导入 | 调用 |
| --- | --- | --- |
| Kotlin | `import demo.score.total` | `total(40, 2)` |
| Go | `import "demo.local/scores/score"` | `score.Total(40, 2)` |

Go 路径由模块名和相对于 `go.mod` 的目录确定，Go 包名默认取 Kotlin 包名的最后一段。
同一个目录要使用同一个 Kotlin 包名。一个编译单元可见的不同目录应使用不同的 Kotlin
包名。多个包可以相互调用。示例里的 `score` 和 `adjust` 就是一个环。

## 维护依赖

先激活配套客户端，或通过 `./kgo` 调用。直接运行未激活的官方 SDK 不会发现 Kotlin
引用。跨模块使用 Kotlin 声明时照常写 Kotlin 导入。调用 Go 的 API 时使用 `go.*` 命名空间。

```sh
go get github.com/google/uuid@v1.6.0
go mod tidy
go mod tidy -diff
go mod vendor
go build -mod=vendor .
```

- 首次添加第三方库时请给出模块和版本，或者在 `go.mod` 写明本地 `replace`。
  只有本地替换、暂时缺少 `require` 时，`tidy` 可以根据 Kotlin 引用补上它。
  版本选择、下载、完整性检查、`go.sum` 和替换规则由 Go 命令处理。
- 客户端读取 Kotlin 文件头，处理别名、反引号、星号和测试文件。遇到可能的全限定调用
  或 `@file:GoBlankImport` 时，用 Kotlin 的轻量语法树区分代码、注释和字符串模板。
  维护依赖不需要运行 FIR 类型检查或生成程序。
- 客户端用临时 overlay 让 Go 在 `tidy`、`mod vendor` 和 `work vendor` 阶段看到包名和
  空白导入。项目中不会留下生成的 Go 文件。删除最后一个 Kotlin 或 Go 引用后，
  可以重新执行 `go mod tidy` 清理依赖。`-diff`、`-modfile` 和 `-C` 保留 Go 的用途。
- `go mod tidy` 的单位是单个模块。若需要脱离工作区发布，应在模块自身声明必要依赖和
  替换。`go work vendor` 在工作区层面处理各成员。
- 已声明的运行时依赖会保留。未声明运行时时，客户端为构建临时挂载配套的 `rt`。
  普通构建使用私有 modfile，工作区使用临时工作区。已有 vendor 时先由 Go 校验原始
  `vendor/modules.txt`，再在临时副本中挂载运行时和循环包。这样离线构建使用 vendor
  中的实际内容。临时副本需要额外磁盘空间。`-mod=readonly` 可显式选择模块模式。
- 已选中的 Kotlin 库如果来自共享模块缓存，编译器读取原始路径，Go 使用临时镜像接收
  AST。客户端不改写已下载的源码。普通 Go 依赖使用 Go 自己的加载路径。

## 编译、可见性与增量重建

1. 根据命令目标、工作区成员和 Go 选择的版本建立包名索引。解析 Kotlin 导入和 Go
   导入，找出需要处理的模块。只在当前模块范围内递归，跳过嵌套模块、隐藏目录、
   `testdata`、`node_modules` 和普通源树中的 `vendor`。
2. 按依赖顺序调用 K2。每个选中模块各自编译、缓存、生成 AST。同一模块内，
   `go build .` 仍会报告未引用 Kotlin 子包中的错误。这是模块级诊断。未选中的
   工作区成员不会进入 K2。库的 `_test.kt` 只在该库本身是测试目标时参与。
3. Kotlin 消费方读取依赖的声明。编译器用 PSI 保留签名、默认参数、`inline` 体和
   `const` 值，并用 K2 的解析结果补齐推断类型。普通函数体不会带到消费方。
   `internal` 在同一模块可见，跨模块引用会被拒绝。Go 侧仍遵循 Go 的导出规则。
4. 对 Kotlin 源码模块之间的环，先在强连通分量内联合推断公开声明，丢弃该轮的发射结果，
   再为每个模块单独检查依赖头文件与 `internal` 可见性。只有分模块检查的产物会注入 Go。
   按实际生成的包依赖合并 Kotlin 参与的环，保留原包入口。跨模块实现包不能使用 Go 的
   `internal` 路径。纯 Go 环和真实初始化环继续报错。源码环内需要 Kotlin 可推断的签名，
   部分递归调用需要显式返回类型。暂不支持跨 vendor 挂载点的环，迁移包也不能使用 cgo 或
   需要文件位置语义的 Go 指令。原包可以转发只读顶层 `val`。可变全局变量不能通过复制维持
   共享状态，若需要在消环后跨包导出，请用访问函数封装，否则编译器会拒绝合并。
5. `KGO_TRACE=1 go build .` 显示每个模块是否启动 K2。只修改库的普通函数体时，
   下游可复用原缓存，Go 会重新链接新的实现。签名变化需要重新分析下游。
   这是保守的源声明缓存，注释、私有声明和部分初始化表达式也可能导致失效。

## 组件边界

多模块构建需要 MixGo 0.4.0 的 `module-roots-v1` 能力。调用方通过
`MIXGO_MODULES` 提供这次允许访问的根目录清单。AmiGo 的返回值只能选取已授权的键。
宿主独立校验每个目录、相对路径、替换授权、冲突和内容摘要。版本 1 的 AST 格式保持不变。
单模块仍可与 MixGo 0.3.0 配合。直接调用 SDK 跳过客户端时，必须自行配置运行时，
也不会自动建立 Kotlin 多模块编译计划。

当前声明文件是编译器私有格式。它们随缓存更新，不需要用户手工提交。不能把
`-modfile` 与需要私有工作区的 vendor 挂载叠加。

## 构建条件与源码覆盖

`Main_linux_amd64.kt`、`Main_windows.kt`、`Main_linux_test.kt` 等使用 Go 的文件名选择规则。
文件开头的 `//go:build feature && !windows` 和旧式 `// +build` 也由 Go 的匹配器处理。
启动器、编译器、`kgobind -tags=feature` 与工作区分析会使用相同的条件。
`go mod tidy` 和 `vendor` 仍需考虑多个目标的依赖。

对存在 Kotlin 源码的模块，命令行可传 `-overlay=edits.json`，使用标准的 `{"Replace":{...}}`
映射。路径相对于命令工作目录。支持当前模块现有目录中的 Kotlin 新增、替换、移除，
以及已选中非测试 Go 文件的内容替换。Go 文件必须保持相同的包和有效的目标条件。
替换后的 Go 声明交给原生类型检查器，实际文件通过 MixGo 授权的 AST 替换机制注入。
不支持通过该入口替换 go.mod、跨模块修改、添加或移除 Go 文件、替换 cgo 文件和通过
GOFLAGS 叠加第二份 overlay。不会把编辑内容写回项目。
