# kgo 的 kCore 适配器

[kgo.kcore.KgoPlatform](src/main/kotlin/kgo/kcore/KgoFrontend.kt) 给编译器宿主提供进程内入口。它在 kgo 自有的 K2 会话中读取 FIR，并在 Go 写回检查后同步交付 IR。常规应用仍使用 MixGo 与 Kotlin AmiGo。普通构建无需 kCore 或 Gradle。

## 构建与回归

先用 JDK 21 在可信的 kCore 源码目录运行 `./gradlew :type:jar :compiler:jar`。运行回归时再执行 `./gradlew :compiler:jvm:installDist`，测试从中取 Gson 对照两版快照。回到已完成 bootstrap 的 kgo 仓库，用 JDK 25 运行以下命令。

```sh
./kgo bootstrap --engine-only --kotlin 2.5.0
./kgo bootstrap --engine-only --kotlin 2.4.21
python3 -B compiler/kcore/build.py --kcore "$KCORE" --engine 2.5.0
python3 -B compiler/kcore/verify.py --kcore "$KCORE"
```

`KCORE` 指向 kCore 源码根目录。`build.py` 从指定引擎加载编译器，使用 kCore 的公开构建入口编译版本绑定的代码。运行时同时加载 `build/frontend/engines/<版本>/jvm/lib` 和 `build/kcore/<版本>` 下的 JAR。每个进程选用同一版本的组件。

## 传入已准备好的模块

```kotlin
val frontend = KgoPlatform().frontend { ir, facts ->
    // 在此处同步消费已通过写回检查的 ir.userFiles 和 facts。
}
val input = ModuleInput(
    name = module,
    target = "kgo",
    sources = sources,
    bindings = headers.map { (path, text) -> Source("bindings/$path", text) }
)
val analysis = frontend.analyze(input)
```

调用者提供同一个模块的源码和实际 Kotlin 声明头文件。示例使用 `./kgo -C project kgobind` 返回的文件映射，包含 `GoStruct.kt`、同包声明和导入的 Go API。输入路径应互异，语言版本和 API 版本由引擎决定。适配器独立装配 `Platforms`，同一注册表内不要同时加入同名示例平台。

- 宿主保留对模块图、标准库、Go 绑定、构建缓存和产物发布的控制。适配器不主动发现依赖，也不执行后续 Go 发射。
- `FrontendBridge.analyzeSources` 在转换 IR 前交出解析结果。只抽取本次业务源与绑定文件。`analysis.result` 保留类型、调用、引用和诊断，绑定文件位置仍指向生成的 Kotlin 头文件。
- K2 或 `KGO_WRITEBACK` 报错时可继续读取部分结果，IR 消费者不会执行。编译器对象只能在同步回调中使用。

[回归脚本](verify.py) 对每个版本重新生成绑定，比较容器与写回、同包互调、泛型互操作、只读写回、赋值类型错误和未解析成员六组事实。另用常规混编入口关闭缓存，检查程序输出及 K2 启动次数。

## IDEA 的原生 kgo 分析进程

为需要 kCore 工作区的开发者额外构建 `--worker`。使用 JDK 25，并先用 JDK 21 在 kCore 构建 `:compiler:jvm:installDist`。两版 K2 分别构建。

```sh
python3 -B compiler/kcore/build.py --kcore "$KCORE" --engine 2.5.0 --worker
python3 -B compiler/kcore/build.py --kcore "$KCORE" --engine 2.4.21 --worker
```

在 `compiler/kcore/fixtures/container` 的 go.mod 旁创建 `kcore.go.json`。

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

在 IDE 的环境中设置 `KGO_HOME` 为本仓库绝对路径，`KGO_JAVA_HOME` 为 JDK 25，可用 `KGO_USE_ENGINE` 选择已构建的引擎。使用 kCore 插件的 **Analyze kCore Module**，选择对应清单。分析进程调用配套的 `kgo kgobind -workspace`，通过标准输入提交已登记的 Kotlin 和 Go 文档。
该命令按当前目标选择模块源文件，准备 Go 投影与 Kotlin 依赖声明，单独缓存编辑器分析。
`engine: kgo` 不再读取手工保存的 `kgobind.json`。普通 `kgobind` 与 `kgobind -model` 仍可用于检查投影。
`sources`、`foreignSources` 用于 IDE 跟踪打开的文件，实际参与 K2 的源码由模块计划确定。
`tests` 可以显式选择测试输入，`buildTags` 是 Go 标签数组。直接调用进程内 `KgoPlatform` 的宿主仍负责提供准备好的输入。

[GoProjections](src/main/kotlin/kgo/kcore/GoProjections.kt) 通过 `GoName` 识别目标包和声明，通过生成头文件的 `go-source` 注释定位源码。`parse`、`parseOrThrow` 与 `parseResult` 指向同一个 `Parse`，各自保留调用方式。Go 的行号、字节列转换为 Kotlin 使用的 UTF-16 半开区间。只读取清单中明确列出的外部文件。宿主也可以通过 `KgoPlatform(goSources = map)` 提供内存内容，键为 Go 绑定中出现的路径，值为逻辑文件及文本。

### 在 IntelliJ IDEA 中验证未保存的文档

在 macOS 上先按上文构建 kgo 工作进程。设置 `IDEA` 为 IntelliJ IDEA 的 `Contents` 目录，`KGO_JAVA_HOME` 为 JDK 25。进入 kCore 后使用 JDK 21 构建插件。

```sh
export KGO_HOME="$PWD"
cd "$KCORE"
./gradlew -PideaHome="$IDEA" :ide:intellij:buildPlugin :ide:intellij:probeJar
KCORE_SMOKE_KGO=1 python3 -B ide/intellij/smoke.py "$IDEA" idea
```

测试在隔离的 IDE 实例中同时修改 Go 参数和 Kotlin 实参，不保存文档。它会核对推断类型、Go 声明来源和磁盘内容，并再次编辑 Go 文件，验证旧诊断和改名预览随即失效。详情见 kCore 下的 `ide/intellij/build/smoke-idea.log`。
