# Kotlin/Go 的 KMR 前端

kgo 的命令行与 IDE 都从 [KgoPlatform](../kgo/src/main/kotlin/kgo/kmr/KgoPlatform.kt) 进入 KMR 的 `Frontend → NativeFrontend → KlibCompiler`。KMR 启动运行在 JVM 上的官方 Kotlin 编译器，使用官方 LightTree、FIR 和 FIR2IR。本路径不依赖 Common Kotlin 编译器、Wasm CLI、Kotlin/JVM 的目标标准库或 IDE 插件。

## 构建

普通开发使用 [kgo 的 bootstrap](../../README.md#从源码构建)。默认情况下无需检出 KMR 或运行 Gradle。

- [源码锁](sources.json) 固定 KMR 版本与宿主源码 ZIP 的 SHA-256。归档包含 `analysis`、`model`、`type`、`compiler:k2` 的源文件与许可。它不包含预编译二进制。
- [宿主构建](../../toolchain/kmr_sources.py)用所选 K2 引擎单独编译 `kmr-k2.jar`，再由 [compiler.py](../../toolchain/compiler.py) 编译 `gokotlin-compiler.jar`。CLI 和 IDE 都只加载选定引擎的一套 JAR。两个 JAR 一同随 Kotlin AmiGo 分发，并参与编译缓存与语法扫描缓存。
- kgo 使用的官方 Kotlin 版本为 2.5.0 和 2.4.21。KMR 原生桥接代码按这两个版本分别构建，不跨版本复用。

升级框架时，维护者先在可信的 KMR 仓库中用 JDK 21 运行 `./gradlew kmrK2SourcesZip`。然后从 kgo 根目录使用 JDK 25 更新固定源码包。把 `KMR_ARCHIVE` 设为对应的 `build/distributions/kmr-k2-sources-<版本>.zip`，其同目录需有 `.zip.sha256`。

```sh
python3 -B toolchain/kmr_sources.py "$KMR_ARCHIVE"
./kgo bootstrap --engine-only --kotlin 2.5.0
./kgo bootstrap --engine-only --kotlin 2.4.21
```

同时保留归档和 `sources.json`。开发时可以将本地 KMR 构建与已固定归档做字节对照。应用构建不扫描相邻源码目录。

## 编译流程与职责

1. Go 规划器选择实际参与编译的模块、构建条件和覆盖文件，收集 Go 及依赖模块的 Kotlin 声明。`kgobind -workspace` 将同一份选择提供给工作进程。
2. [命令行](../kgo/src/main/kotlin/kgo/Joint.kt) 关联逻辑路径和物理路径。[IDE 工作进程](src/worker/kotlin/kgo/kmr/Workspace.kt) 传入内存文本。KMR 以稳定的顺序构造同一份输入快照。只有用户文件发射 Go 代码。
3. [Go 平台](../kgo/src/main/kotlin/kgo/frontend/GoTarget.kt) 选择目标内建类型、Go 标准库和协程版本。它用官方 Kotlin 编译器的 Wasm 风格会话配置支持 `external` 声明与自定义内建类型。最终生成 Go AST，不生成 Wasm 或 KLIB。
4. KMR 注册前端扩展，解析 FIR 并在转换前捕获可用事实。目标错误不会交付 IR。Go 过滤不适用的 Web 规则，将用户文件的覆盖检查延后至 FIR2IR 后，保留 Go 方法的继承链接。
5. 平台在 IR 被修改前保存常量、文档、源码名称及跨模块 API。Go 类型集检查和复制写回通过后，KMR 在当前线程内同步交付 IR。kgo 继续完成专门化、协程、Go 生成和 `.bir` 注入。消费者不得让编译器对象逃出回调。

## 编译器宿主

使用 `build/frontend/engines/<版本>/jvm/lib/*` 类路径。源码、声明头使用不同的逻辑路径。`headers` 为 `./kgo -C project kgobind` 返回的 Kotlin 文件内容，包含 `GoStruct.kt`、同包声明和 Go 投影。多模块输入可使用 `kgobind -workspace`。

```kotlin
val frontend = KgoPlatform().frontend { module, facts ->
    // 在当前会话内使用 module.irModule、module.userFiles、module.irBuiltIns。
}
val input = ModuleInput(
    name = moduleName,
    target = "kgo",
    sources = sources,
    bindings = headers.map { (path, text) -> Source("bindings/$path", text) }
)
val result = frontend.analyze(input).result
```

[GoProjections](../kgo/src/main/kotlin/kgo/kmr/GoProjections.kt) 将 `parse`、`parseOrThrow`、`parseResult` 等绑定到同一份 Go 源码。提供 `KgoPlatform(goSources = map)` 时，键为绑定中报告的路径，值为包含逻辑路径和文本的 `Source`。仅使用明确提供的文件，Go 字节位置转换为 UTF-16 区间。

## IntelliJ IDEA

先用 JDK 21 在 KMR 运行 `./gradlew :compiler:jvm:installDist`，给可选的工作进程提供 Gson。使用 JDK 25 在 kgo 根目录执行以下命令。`KMR` 指向当前 KMR 检出目录，默认是 `../kmr`。

```sh
python3 -B compiler/kmr/build.py --kmr "$KMR" --engine 2.5.0
python3 -B compiler/kmr/build.py --kmr "$KMR" --engine 2.4.21
python3 -B compiler/kmr/verify.py --kmr "$KMR"
```

在 [container](fixtures/container) 的 go.mod 旁创建 `kmr.go.json`。

```json
{
  "name": "demo",
  "variant": "native",
  "target": "kgo",
  "engine": "kgo",
  "sources": ["Main.kt"],
  "buildTags": [],
  "foreignSources": ["greeting/greeting.go"]
}
```

为 IDE 设置 `KGO_HOME`、`KGO_JAVA_HOME`（JDK 25），可通过 `KGO_USE_ENGINE` 选择版本。运行 **Analyze KMR Module**。新工作进程位于 `build/kmr/<版本>/worker`，入口为 `kgo.kmr.WorkspaceKt`。KMR 插件能够识别旧的 Go 清单 `kcore.json`、`kcore.go.json`。Go 诊断始终使用当前模块输入，旧 `kgobind.json` 可以删除。未保存的文档需登记在 `sources`、`foreignSources` 中，`tests` 可显式选择测试输入。

## 验证

`./kgo check` 运行混编回归。以下命令还可以运行迁移后的目标前端测试和实际 IDE 验收。前端单测使用 JUnit Platform Console standalone，默认也可从本地 Gradle 缓存查找 JUnit 6.0.3。IDE 验收使用隔离的 macOS IDEA，`IDEA` 为安装包的 Contents 目录。

```sh
python3 -B compiler/kmr/test_frontend.py --engine 2.5.0 --junit "$JUNIT"
python3 -B compiler/kmr/test_frontend.py --engine 2.4.21 --junit "$JUNIT"
export KGO_HOME="$PWD" KGO_JAVA_HOME="$JAVA_HOME"
cd "$KMR"
# 以下 Gradle 命令使用 JDK 21。
./gradlew -PideaHome="$IDEA" :ide:intellij:buildPlugin :ide:intellij:probeJar
KMR_SMOKE_KGO=1 python3 -B ide/intellij/smoke.py "$IDEA" idea
```

[工作进程回归](verify.py)验证双版本快照、错误程序的部分事实、错误时零交付、同包编译次数、跨模块引用、Go 来源和未保存的双语言文档。IDE 验收还会再次修改 Go 文档，检查旧的改名预览失效。
