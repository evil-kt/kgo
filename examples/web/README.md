# 用 Kotlin 调用 Gin 和 Fiber

## 日和咖啡

两个应用都在 `/` 提供同一个点单台。选一个框架启动，打开浏览器就能选择饮品、修改杯数、填写取餐名和提交订单。在「订单看板」中可以取消待制作订单，或依次点击「开始制作」「制作完成」「确认取餐」。另开一个窗口访问同一个地址，能看到同一队列，页面每 3 秒同步一次。

[订单逻辑](counter/Counter.kt)和[页面](counter/Page.kt)放在公共 Kotlin 模块中。[Gin](gin/CounterRoutes.kt) 与 [Fiber](fiber/CounterRoutes.kt) 分别负责路由、请求绑定和响应。页面中的 HTML、CSS、JavaScript 与 SVG 随服务端编译进二进制，无需额外的前端构建步骤或静态文件目录。Go 代码仅用于测试。

每个进程在内存中最多保留 100 个活动订单。取消或取餐后立即移出队列。两个应用独立运行时互不共享数据，重启后清空，订单号从 1 开始。示例不包含登录、支付、持久化或跨实例同步。

### 订单接口

| 方法和路径 | 行为 |
| --- | --- |
| `GET /v1/menu` | 获取六款饮品，`cents` 的单位为分 |
| `GET /v1/orders` | 按单号返回所有活动订单 |
| `POST /v1/orders` | 按服务端单价计费，返回 201 和新订单。每个 SKU 只能出现一次，每种限 1 到 99 杯 |
| `PATCH /v1/orders/:id` | 只允许从 `waiting` 按顺序推进到 `making`、`ready` 和 `done` |
| `DELETE /v1/orders/:id` | 只允许取消 `waiting` 状态的订单 |

```sh
curl -i -H 'Content-Type: application/json' -d '{"name":"小夏","items":[{"sku":"coffee","quantity":2},{"sku":"latte","quantity":1}]}' http://127.0.0.1:8091/v1/orders
curl -i -X PATCH -H 'Content-Type: application/json' -d '{"status":"making"}' http://127.0.0.1:8091/v1/orders/1
```

两杯经典美式和一杯燕麦拿铁合计 1550 分。第二条命令中的 `1` 换成实际返回的 `id`。状态冲突或队列已满返回 409，找不到订单返回 404，无法解析的 JSON 返回 400，字段校验不通过返回 422。并发更新通过 `AtomicReference` 发布新的订单快照。两个请求同时把同一单从待制作改为制作中，只有一个会成功。

## 原有接口

| 应用 | 请求 | 主要验证项 |
| --- | --- | --- |
| [Gin 目录服务](gin/Main.kt) | `GET /v1/prices/:sku` | 路由组、路径参数、商品不存在时返回 404 |
| Gin | `POST /v1/quotes/:sku` | `ShouldBindJSON` 写入 Kotlin 对象、数量校验、按分计算总价 |
| [Fiber 文本服务](fiber/Main.kt) | `GET /v1/greet/:name?prefix=Hi` | Go 函数类型别名、中间件、查询参数默认值 |
| Fiber | `POST /v1/analyze` | 绑定 JSON、按空白分词、转小写、去重和选取最长词 |

## 运行

从已完成 [bootstrap](../../README.md) 的 kgo 根目录执行。升级 kgo 源码后请先重建编译器。首次运行需要 Go 模块代理或预先准备好的模块缓存。两个示例通过相对路径引用 `../counter`，请保留三个目录的位置。任选下列一条命令即可体验完整流程，按 Ctrl+C 停止。默认只监听本机，可通过 `PORT` 环境变量更换端口。

```sh
./kgo -C examples/web/gin run .
```

```sh
./kgo -C examples/web/fiber run .
```

打开 [Gin 点单台](http://127.0.0.1:8091/) 或 [Fiber 点单台](http://127.0.0.1:8092/)。也可以在另一个终端调用原有的示例接口。

```sh
curl -i http://127.0.0.1:8091/v1/prices/tea
curl -i -H 'Content-Type: application/json' -d '{"quantity":3}' http://127.0.0.1:8091/v1/quotes/coffee
curl -i 'http://127.0.0.1:8092/v1/greet/Go?prefix=Hi'
curl -i -H 'Content-Type: application/json' -d '{"text":"Kotlin Go GO"}' http://127.0.0.1:8092/v1/analyze
```

三份咖啡的总价为 1350 分。最后一项返回 `{"words":3,"unique":2,"longest":"kotlin"}`。两端都会添加 `X-Service` 响应头。发送损坏的 JSON 会收到 400，发送数量超出 1 至 100 的订单或仅含空白的文本会收到 422。

## 测试

[Gin 测试](gin/catalog_test.go)通过 `net/http/httptest` 驱动 `Catalog()` 返回的 HTTP 处理器。[Fiber 测试](fiber/text_test.go)通过 `TextService()` 返回的 `*fiber.App` 的 `Test` 方法发送请求。测试无需启动常驻服务。

```sh
./kgo -C examples/web/gin test -v .
./kgo -C examples/web/fiber test -v .
```

[Fiber 泛型参数测试](fiber/parameters_test.kt)通过测试专用路由验证 `query<Int>`、`params<Long>` 和
`getReqHeader`，覆盖 Fiber 的 15 种 `GenericType`、缺失或错误的输入，以及
`gofiber/utils/v2` 中使用私有类型集的字节与字符串函数。详见[类型投影说明](../../toolchain/PROJECTION.md#go-泛型类型集)。

需要验证点单流程时，在 kgo 根目录运行以下命令。脚本使用 Python 3 标准库，在临时目录构建两个服务，再通过本机随机端口分别验证菜单、下单、状态冲突、取消、并发读写和队列容量，结束后自动关闭服务。支持 Go 竞态检测时使用 `--race`，其他环境可以省略。

```sh
python3 -B examples/web/check.py --race
```

这些示例依赖第三方模块，可独立运行，不纳入默认离线检查。

## 互操作要点

- Go 导入路径中的 `gin-gonic` 映射成 Kotlin 包名 `gin_gonic`。Gin 接收具名的 `HandlerFunc`，可以直接传尾随 lambda。
- Fiber v3 的注册参数为 `any` 或 `...any`。先显式写出导入的 `Handler` 类型，再将回调交给 `use`、`get`、`post`。这样 kgo 能在调用处把返回的 `GoError?` 适配为原生 `error`。请在传递给 Go 前保留别名类型。
- `@GoTags("json")` 提供 Go JSON 编解码器使用的字段标签。可写请求字段定义为 `var`。每次请求单独创建输入对象，处理结束后不保留框架的上下文。
