# 来源与分发说明

| 组件 | 本仓库的使用方式 | 许可证与来源 |
| --- | --- | --- |
| gokotlin | 编译器、标准库声明、Go 运行时和既有示例的起点。当前分支已修改这些组件 | [上游版本](https://github.com/CaspianVahagn/gokotlin/tree/a46fe607bed82678004a56287036fe12f9c26b4d) · [Apache 2.0](LICENSE) |
| KMR | 官方 K2 驱动和公共模型。源码归档内附 Apache 2.0 许可，打包后位于 `kmr-k2.jar!/META-INF/kmr/LICENSE` | [上游源码](https://github.com/evil-kt/kmr) · [许可证](https://github.com/evil-kt/kmr/blob/master/LICENSE) |
| Kotlin | 公共 API、常用算法与语义参考。定种子随机序列、区间采样和 Duration 的表示与计算已移植到 Go | [Kotlin 源码](https://github.com/JetBrains/kotlin) · [许可证](https://github.com/JetBrains/kotlin/blob/master/license/LICENSE.txt) |
| kotlinx.coroutines | 协程 API 和行为参考。Go 运行时实现了续体调度、任务树、通道与 Flow | [上游源码](https://github.com/Kotlin/kotlinx.coroutines) · [许可证](https://github.com/Kotlin/kotlinx.coroutines/blob/master/LICENSE.txt) |
| AtomicFU | 协程 1.8.0 与 1.11.0 的 JVM 参考测试分别锁定 0.23.1 与 0.32.1，Go 端测试用标准库原子布尔值记录资源状态。应用程序和二进制包不包含该测试依赖 | [上游项目](https://github.com/Kotlin/kotlinx-atomicfu) · [0.23.1](https://repo.maven.apache.org/maven2/org/jetbrains/kotlinx/atomicfu-jvm/0.23.1/) · [0.32.1](https://repo.maven.apache.org/maven2/org/jetbrains/kotlinx/atomicfu-jvm/0.32.1/) |
| Unicode | [生成器](stdlib/generate/characters.py) 使用 Python 3.13 提供的 Unicode 15.1.0 数据生成分类与大小写展开表。[正则数据生成器](stdlib/generate/unicode_regex.py)从 [UCD 15.1.0](https://www.unicode.org/Public/zipped/15.1.0/UCD.zip) 提取字素属性、规范化映射、区块、镜像属性和分割测试向量 | [Unicode 许可](https://www.unicode.org/license.txt) · [随运行时保留的通知](rt/UNICODE-LICENSE) |
| MixGo | 可独立构建的 Go 宿主。构建过程用 overlay 接入 Go SDK | [宿主说明](https://github.com/IceCream-QAQ/MixGo/blob/d4aa08535b6b0ba3de4b9f6757394a28cca39935/README.md) · [Go 代码、许可和专利说明](https://github.com/IceCream-QAQ/MixGo/blob/d4aa08535b6b0ba3de4b9f6757394a28cca39935/THIRD_PARTY.md) |

本项目保留 [项目通知](NOTICE)、[运行时许可证](rt/LICENSE)、[运行时通知](rt/NOTICE)。另见[宿主通知](https://github.com/IceCream-QAQ/MixGo/blob/d4aa08535b6b0ba3de4b9f6757394a28cca39935/NOTICE)。K2 编译器依赖按 [2.4.21 清单](toolchain/jars.json) 或 [2.5.0 清单](toolchain/jars25.json) 获取。Kotlin AmiGo 的 Go 客户端也使用 golang.org/x/mod 与 golang.org/x/tools，随包保留相应的 [Go 许可](https://github.com/IceCream-QAQ/MixGo/blob/d4aa08535b6b0ba3de4b9f6757394a28cca39935/third_party/go/LICENSE) 与 [专利说明](https://github.com/IceCream-QAQ/MixGo/blob/d4aa08535b6b0ba3de4b9f6757394a28cca39935/third_party/go/PATENTS)。

JDK、外部标准库源码归档和 Go SDK 由构建环境提供。精简包从本地目录或 Maven Central 获取 JVM 依赖，离线包附带校验过的依赖。

原生程序不加载 JVM 或 kotlinx.coroutines 的 JVM 实现。运行对照测试时，测试脚本会另外调用参考 JVM 编译器和对应的标准库。

## 上游文件的修改声明

kgo 贡献者修改过的 gokotlin 源文件在文件头注明来源和 Apache-2.0 许可。迁移或拆分过的实现保留相同的来源说明。保留生成文件的首行标记和扩展的 `gokt-ext-go` 指令，后面紧接许可与修改声明。重新生成标准库后可用 `python3 -B stdlib/generate.py --check --unicode` 核对输出。

`go.sum` 和修改过的 `.out` 预期输出文件需要保持数据格式。它们的声明放在相邻的同名 `.license` 文件中，随源码一起分发。Go 测试快照保留生成标记和修改声明。由 kgo 重新生成的用例见[方言迁移说明](docs/dialect-audit.md)。
