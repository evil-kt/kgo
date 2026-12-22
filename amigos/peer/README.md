# AmiGo Peer Protocol

[MixGo 的上下文协议](https://github.com/IceCream-QAQ/MixGo/blob/d4aa08535b6b0ba3de4b9f6757394a28cca39935/protocol/README.md#invocation-context) 只公开注册快照。本目录是 kgo 根模块中的 AmiGo 通信包。它定义服务发现、版本选择和本地调用规则，依赖仅有 Go 标准库。MixGo 不导入该模块。双方可以在保持上下文和 AST 契约不变的前提下独立升级。

## 声明扩展名和能力

两个可选字符串数组都放在 `amigo.json` 的 `metadata` 中。MixGo 保持 v1 严格清单格式，原样转交 metadata，注册阶段不做语言过滤。下面是 [Formula AmiGo](../formula/amigo.json) 的公开元数据。

```json
{
  "extensions": ["formula"],
  "capabilities": [
    "ami:stable:1.0",
    "go.exports:stable:1.0",
    "go.exports:stable:2.0"
  ],
  "services": {
    "go.exports": {
      "transport": "stdio",
      "program": "amigo.py",
      "args": ["--exports"],
      "versions": [1, 2]
    }
  }
}
```

- **extensions** 用于发现候选。只填小写后缀，无点、路径和通配符。首字符是 a–z 或数字，后续还允许 `_`、`+`、`-`。可以列出多个后缀，也可以传 `[]`。同一清单内不得重复，不同 AmiGo 可以声明相同后缀。每个 AmiGo 自行判断输入，仍可处理没有源文件的生成任务。
- **capabilities** 是对外提供的能力集合。使用 `协议名:通道:主版本.次版本`。名称以小写字母开头，允许小写字母、数字、点、下划线和连字符，通道不含点。版本是两个无前导零的非负整数。只比较相同名称、相同通道中双方明确支持的版本，按整数对取最大值。1.10 高于 1.9，1.1 不自动兼容 1.0。
- **ami:stable:1.0** 表示理解本发现约定。每个服务分别声明具体能力和入口。调用方使用自己的客户端能力与对方的服务能力求交集。Kotlin AmiGo 目前只消费 go.exports，所以 [Kotlin 清单](../../toolchain/amigo.json) 只公开基础约定和 kt 后缀。
- 两个数组均无顺序优先级。省略与显式空数组语义不同。空值 null、非字符串、重复值和非法格式会在 AmiGo 端解析时被拒绝。MixGo 不读取这些约定，忽略它们的旧扩展照常接收 AST 回调。

## 与旧清单互操作

[匹配代码](advertisement.go) 在现有 peer 模块内。可选能力未匹配时 `Select` 返回 false。没有请求的服务入口就不发起通信，声明标签本身不授予任何执行权限。对于已经发布的 go.exports 入口，Kotlin/Go 要求能协商出一个可用版本。

| 清单 | 服务发现行为 |
| --- | --- |
| 缺少 capabilities | 按原 services 中的整数 versions 列表协商 |
| 声明 capabilities，省略 versions | 按能力标签协商，仍需指定服务入口 |
| 两者都声明 | 校验 stable 通道的 N.0 与旧版本集合一致，冲突时拒绝调用 |
| capabilities 为 [] | 不提供任何能力，不回退到旧列表 |

当前 stdio 服务信封用整数版本。只把 stable 通道的 N.0 映射为整数 N。开发通道和非零次版本不参与这项映射。发布给旧客户端时保留 versions 兼容副本。Kotlin/Go 只解析所请求服务的清单，其他自定义元数据保持不透明。

## 直接调用

1. 以注册 ID 识别 AmiGo。读取本次调用的公开目录，跳过自己，按服务名称发现其他 AmiGo。只解析自己理解的公开元数据，无须扫描项目寻找程序。
2. 发起方取双方支持版本中的最高版本。找不到服务时可以独立工作。当前 Kotlin/Go 对已声明但版本不相交的 go.exports 报错。服务实现版本和服务协议版本彼此独立。
3. 本地 stdio 约定用清单目录下的相对路径启动公开的查询入口，直接传入参数。不得把 AST 回调当作查询接口。以读原始工程为准，即使对方的 AST 回调还没有开始，也要能独立回答。
4. 查询是一跳只读操作。查询端不等待主回调，不读取其他 AmiGo 的临时 AST，不再发起查询。客户端设置 AST_PEER_QUERY=1，并禁止自调用和嵌套调用。进程间不共享可变状态。声明和使用方可另行定义新传输方式。
5. 一次发送一个 JSON 请求，stdout 只返回一条 JSON 响应，诊断写 stderr。响应必须回显 caller、callee、service 和 version。当前客户端设 5 秒超时和 4 MiB 回复上限。错误或不兼容直接报告，不能静默切换协议重试。
6. 只在公开信息里发布允许其他可信本地程序读取的资源。注册的命令及查询入口均以当前用户身份执行，快照只读标记不提供进程隔离。

## go.exports 服务

```json
{
  "caller": "kotlin.go",
  "callee": "formula",
  "service": "go.exports",
  "version": 2,
  "data": {
    "root": "/work/demo",
    "target": "go1.27.5",
    "os": "darwin",
    "arch": "arm64",
    "cgo": false,
    "tags": []
  }
}
```

根目录、目标和构建标签来自当前请求。没有标签时 tags 可以为空或 null。回复保留信封，把 data 替换为协商版本所定义的声明。

**v1** 只提供无参、单返回值函数。

```json
{"functions":[{"package":"main","name":"Score","result":"int"}]}
```

**v2** 按包分组，显式传输参数和返回类型列表。

```json
{"packages":{"main":[{"name":"Score","inputs":[],"results":["int"]}]}}
```

当前例子按包名匹配同一模块中已有的包，要求导出名称和包名可唯一识别。Kotlin/Go 接收 string、bool、int、int32、int64、float32 和 float64，返回值最多一个。重复或不支持的签名会报错。响应只传签名，函数体仍由提供方自己的 AST 回调生成。

Kotlin/Go 在使用缓存前获取签名，规范化、排序后加入原有 Go 声明投影，投影内容参与 K2 缓存键。只改函数体时可以复用 K2 结果，目标文件由 Go 缓存按新 AST 更新。go kgobind 由项目客户端直接执行，会从显式清单构造同样的公开目录。

## 验证

```sh
GOWORK=off go -C amigos/peer test ./...
(
  . build/kgo/activate
  python3 toolchain/tests/verify_peers.py
  python3 toolchain/tests/verify_discovery.py
)
```

[peer 示例](../../examples/peer) 使用 Go → Kotlin Answer → 公式 Score → Kotlin Base。测试交替注册顺序、两版服务、错误回复以及旧 AST 请求兼容性。服务层没有提供任意跨语言的联合类型推断、复杂泛型协商或多模块依赖求解。
