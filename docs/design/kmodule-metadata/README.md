# KModuleMetadata v1 设计提案

**评审稿，尚未进入生产编译器。** 提议让 Kotlin AmiGo 在 K2 解析完成后导出源级描述，在运行时按 Go 模块聚合为 `KModuleMetadata`。默认关闭。只需要查询时，二进制不保留反射调用入口。需要动态调用时，由应用选择具体声明和操作。

首个可交付目标是让跨模块框架能够可靠回答三个问题。这个类来自哪个模块，公开的构造参数与属性是什么，以及当前构建允许调用哪些入口。Kotlin 和 Go 共用相同的描述与检查。Kotlin/JVM `kotlin-reflect` 的完整兼容性是后续目标。

| 评审内容 | 入口 |
| --- | --- |
| 身份、类型、协议和演进 | [格式契约](FORMAT.md) |
| 编译接入、链接、调用与缓存 | [编译与运行时](RUNTIME.md) |
| 原型实测、独立验证和成本 | [证据与复验](EVIDENCE.md) |
| 可机器读取的契约 | [描述片段](schema/fragment.schema.json) · [构建策略](schema/policy.schema.json) · [内部绑定](schema/link.schema.json) |
| 代表性输入 | [跨包 Go 类型](examples/interop.kmd.json) · [嵌套切片](examples/shapes.kmd.json) · [递归泛型](examples/more.kmd.json) · [属性与注解](examples/people.kmd.json) |

## 建议先定下的边界

| 决策 | 实际影响 |
| --- | --- |
| 以原始 Go module path 和 Kotlin 声明路径定位符号 | 包重命名、模块迁移按显式 API 变化处理。文件移动、空行变化、编译器改名和包循环合并不改变符号 ID |
| 每个源文件产生一个自足片段。运行时只聚合已链接的包 | 不出现导入所有库包的总入口。单纯查询名字不会让未使用的包进入二进制 |
| 公开描述、构建选择、可执行映射分开 | 变更调用选择时，声明的逻辑身份和描述内容保持不变。离线 JSON 不能创建可执行函数 |
| Kotlin 声明以 K2 为准，Go 类型事实由绑定器提供 | 保留 Go 别名、值和指针方法集、匿名接口与具名函数的差异。不会靠 Go 存储形态猜回 Kotlin 类型 |
| 私有源 ABI 继续服务 K2 分离编译 | `.bir.api` 仍保留编译需要的签名、默认值和内联体。反射片段不分发函数体，也不替代 PSI |
| 不修改 MixGo 协议 | 逻辑描述、调用选择和运行时全部属于 Kotlin AmiGo 与其 `rt`。宿主继续处理普通 AST |

例如，`internal` 成员即便被内联体引用，也不会因此获得公开反射入口。`var title: String private set` 可以显示为可变且 setter 私有，应用只能选择公开 getter。同名函数会返回一组候选，调用前必须选定准确的签名。

## 一条具体查询

以下为候选 API 片段，假设位于一个函数体中。实际可运行的是随附的契约和模型测试。

```kotlin
val module = kotlinModule("demo.local/sliceinfo") ?: return
val type = module.classifier("demo.shapes.Shapes") ?: return
val matrix = type.declaredMembers.single { it.name == "matrix" }

check(matrix.returnType == typeOf<GoSlice<GoSlice<String>>>())
if (matrix.canCall) {
    val instance = type.constructors.single().callBy(emptyMap())
    val rows = matrix.call(instance) as GoSlice<*>
    check(rows.size == 2)
}
```

`Shapes` 的[描述](examples/shapes.kmd.json)保存了二维切片、可空字符串槽位和星投影。示例[构建策略](examples/selected.policy.json)为该类选择了 6 个操作。[绑定计划](examples/shapes.link.json)把它们对应到私有入口。`projected(GoSlice<*>)` 有描述，不能通过这个版本的调用入口执行。

## 落地顺序

| 阶段 | 工程任务 | 放行条件 |
| --- | --- | --- |
| A　稳定身份和离线导出 | 统一编译器中的类型参数键、声明来源与 Go 类型事实，导出 v1 片段 | 两个 K2 引擎对同一逻辑声明产生一致 ID。迁移文件、重排表、修改普通函数体不改变 ID。损坏输入有明确诊断 |
| B　只读运行时 | 接入 `KClass` 和 `KType`，注册已链接包，验证缓存与并发 | Kotlin 与纯 Go 客户端均能查到库的可见声明。泛型类只有类字面量引用也能保留，未选中包仍裁剪。关闭时不新增登记 |
| C　显式调用 | 公开构造器、顶层函数、最终类方法和属性访问器按策略生成入口 | 过期策略被拒绝。默认参数有依赖和副作用时结果与直接调用一致。私有 setter、错误切片类型和错误接收者均被拒绝 |
| D　扩大 Kotlin 标准接口覆盖 | 补 `KCallable`、`KParameter`、`KFunction`、`KProperty`，再处理继承视图、具体泛型与挂起调用 | 每个子集均提交兼容性用例和产物体积数据。未支持的成员保留可查询状态与原因 |

推荐先合入 A 和 B。原型小程序在只保留描述时增加 1.45%，可调用档增加 31.09%。后者还有链接保活的额外代价。正式性能门槛应由现实项目的对照构建制定。

## 仍需评审

1. 首版是否同时公开 protected 的描述。当前草案保留描述并禁止直接调用。若只需要公开 API，可先在输出阶段进一步收窄。
2. 首版授权严格绑定整个描述片段。同文件内另一条声明变化也可能要求刷新选择。是否在实际使用后增加更细粒度的声明契约摘要。
3. 对仅有字符串引用的框架，是否另建显式包保留清单。当前方案要求应用显式引用包，避免产生新的隐式依赖。
4. 是否在第二版引入压缩或更紧凑的二进制表达。先用实际测量区分索引、描述、桥接代码和被保活依赖的成本。

## 快速复核

在本目录使用 Python 3.10 或更高版本。下面两条命令不需要联网，不需要 JVM，也不会修改工程。

```sh
python3 -B tools/kmd.py examples/*.kmd.json
python3 -B tests/test_contract.py
```

默认会跳过外部 Go SDK 对照与旧实验回放，已记录的向量仍会核对。完整命令、实测值和证据范围见[复验说明](EVIDENCE.md)。整个目录可原样放入项目文档树。这里的脚本只供设计复核，不参加 `go build`。
