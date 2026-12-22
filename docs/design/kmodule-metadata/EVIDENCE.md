# 证据与复验

本目录有三种证据。已有原型实际完成过 Kotlin 编译与运行。v1 参考工具验证文件格式和身份规则。独立 Go 模型验证调用位图与并发发布。这些结果各自对应不同的实现，尚未将本提案的全部机制联编到生产版本。

## 1　历史原型已验证的能力

[原始证据的摘要清单](evidence/sources.json)逐项与前两次交付的 SHA256SUMS 核对。

- [0.3.0 跨模块执行记录](evidence/linked-prototype.txt)包含独立 Kotlin 与 Go 调用方、泛型类只有类字面量引用、包循环合并后的跨包调用。样例使用两个实际链接的 Kotlin 源文件，共 53 条声明，27 个入口，含 20 个构造器、函数或 getter、1 个 setter 和 6 个默认表达式入口。
- [0.4.0 联编实验](evidence/slices-prototype.txt)在独立补丁中查询了 `GoSlice<GoSlice<String>>` 和 `GoSlice<String?>`，通过动态调用检查共享写入、nil 状态和类型拒绝，并再次命中两个模块的缓存。这证明部分具体布局可用。未实现对任意泛型、平台类型或 Go 接口的动态调用。
- [原型数据](evidence/prototype.json)表明可调用档的同两份 JSON 在两组编译工具中逐字节相同。两组分别是 Go 1.27.5 与 K2 2.5.0、Go 1.26.5 与 K2 2.4.21。不能据此推断所有源文件和所有编译器版本都会产生完全相同的文本。

### 原型二进制成本

下表来自 macOS arm64 上 Go 1.27.5 和 K2 2.5.0 的旧实验。三个目标使用同一个普通程序、相同裁剪参数，该程序自身不主动调用反射 API。

| 原型模式 | 载荷字节 | 可执行文件字节 | 相对关闭 |
| --- | ---: | ---: | ---: |
| 关闭 | 0 | 2,471,042 | 基准 |
| 仅描述 | 17,287 | 2,506,770 | +35,728，约 1.45% |
| 开启原型支持的调用 | 17,068 | 3,239,170 | +768,128，约 31.09% |

可调用档以部分整数槽号替换了原因文本，载荷略小。它仍会让更多方法实现和依赖留在最终程序中。**实际包体积不能仅按 JSON 大小估计。** 上表不提供新版本的固定增长比例。

对预先解析的 `sum` 做 1,000 次内存分配采样。直接调用均为 0 次，`call` 均为 2 次，缓存后的类查询均为 1 次。省略一个参数的 `callBy` 在[Go 1.27.5 和 K2 2.5.0](evidence/allocations-go1.27.5.txt)中每次 3 次，在[Go 1.26.5 和 K2 2.4.21](evidence/allocations-go1.26.5.txt)中每次 2 次。两组同时改变两个变量，没有分离各自的影响。

## 2　这份 v1 草案的实测

### 同一批公开声明

[转换脚本](tools/replay.py)读取上述两代引擎产出的两个原型文件，比较原始内容和两种模式下的公开记录，再把它们投影为本草案的 [People](examples/people.kmd.json) 与 [More](examples/more.kmd.json)。移除 5 条 private 与 1 条 internal，公开样本共有 47 条。**这里的 47 是声明数量，与 Go 生态互操作测试的 47 个模块无关。**

为了让两边承担相同任务，旧版基准也过滤私有声明，并移除旧的入口、缺省求值槽和未支持原因。两边使用相同的规范化 JSON 编码。压缩比较采用逐文件 zlib 级别 9 后求和，未将压缩建议作为正式格式。

| 内容 | More 字节 | People 字节 | 总计 | 逐文件 zlib 总计 |
| --- | ---: | ---: | ---: | ---: |
| 原型全部 53 条含调用字段 | 8,452 | 8,616 | 17,068 | 2,231 |
| 原型公开 47 条，去调用字段 | 7,371 | 7,627 | 14,998 | 1,891 |
| v1 公开 47 条，去重类型表 | 6,486 | 6,273 | 12,759 | 1,908 |

v1 在这个样本中未压缩体积减少 2,239 字节，约 14.9%。压缩后反而多出 17 字节，约 0.9%。结果包括字段命名、去除可推导的限定名、参数归一化和类型表变化的综合影响，未单独归因。转换器只适用于这两份固定样例，不是任意旧产物的升级工具。此处不含私有入口表、机器码或编译期头文件。

[Shapes](examples/shapes.kmd.json) 是依据 0.4.0 联编实验手工编制的契约向量。[Interop](examples/interop.kmd.json) 是为本轮跨包别名、匿名接口与具名函数适配设计的人工向量。编译器尚未直接发射这些 v1 文件。

### 兼容性检查

| 测试 | 结果 |
| --- | --- |
| [Ajv 8.20.0](evidence/ajv.txt) | 3 份 Draft 2020-12 Schema 均在严格模式编译成功，8 个正例与 24 个结构负例通过 |
| [Python 与 Go 1.26.5](evidence/suite-go1.26.5.txt) · [Python 与 Go 1.27.5](evidence/suite-go1.27.5.txt) | 在每套 SDK 中执行 22 项契约检查，全部通过。包含历史输入回放和真实 SDK 的交叉检查 |
| [Go 1.26.5](evidence/go1.26.5.json) · [Go 1.27.5](evidence/go1.27.5.json) | `go/types` 的 13 项判定逐项一致。两版分别独立计算并核对 4 个片段的规范化摘要 |
| [Go 1.26.5 竞态检查](evidence/bridge-go1.26.5.txt) · [Go 1.27.5 竞态检查](evidence/bridge-go1.27.5.txt) | 四个独立 Go 测试分别以 `-race -count=2` 运行，覆盖默认值求值顺序、显式 null、位图边界和批量发布 |

[Go 对照程序](tests/types.go)用真实 `go/parser`、`go/types` 处理小型独立 Go 包。方法顺序与参数名变化不影响匿名接口身份，改变 variadic、结果或未导出方法所属包则不再相同。示例的值类型不实现接口，其指针实现。两个不同定义的函数类型不能互相直接赋值，匿名同签名函数能赋给该具名类型。这里只测试所列结构，不能推导整个 Go 类型系统的兼容性。

## 3　如何重现

从本目录运行，Python 只使用标准库。本目录没有运行时依赖。所有命令均可在无需下载源码的情况下复核，外部工具和原始归档按需要另备。

```sh
python3 -B tools/kmd.py --symbols examples/*.kmd.json
python3 -B tests/test_contract.py
```

第二条默认运行本地向量，跳过需要外部输入的两项。准备 Go SDK 和 0.3.0 的 `Kotlin-Go-Reflection-Study` 目录后，可运行完整检查。

```sh
export KMD_GO=/path/to/go/bin/go
export KMD_STUDY=/path/to/Kotlin-Go-Reflection-Study
export GOENV=off GOWORK=off GOPROXY=off GOTOOLCHAIN=local GOTELEMETRY=off
python3 -B tests/test_contract.py
python3 -B tools/replay.py "$KMD_STUDY"
"$KMD_GO" run tests/types.go
CGO_ENABLED=1 "$KMD_GO" test -race -count=2 -v tests/bridge_test.go
```

以两版 SDK 分别执行。竞态检测需要相应的本机 C 工具链。可选的独立 Schema 检查使用 Node 和 Ajv 8，将 `NODE_PATH` 指向已有的依赖目录。

```sh
NODE_PATH=/path/to/node_modules node tools/ajv.cjs
```

离线 [Python 检查器](tools/kmd.py) 实现了当前三份 Schema 使用的关键字和一组语义检查，能检测重复键、越界引用、循环、错误的声明所有者、重载冲突、非法授权和错误绑定。它不完整实现通用 JSON Schema，不验证所有 Kotlin 语义、外部加载器的真实性或所有 Go 可赋值规则。部署仍需编译器及独立运行时检查。Go 测试是提案模型，尚未加入 Kotlin/Go `rt`。
