package main

import go.github.com.gin_gonic.gin.ContextPtr
import go.github.com.gin_gonic.gin.EnginePtr
import web.counter.*

private fun ContextPtr.reply(result: Reply) {
    header("Cache-Control", "no-store")
    json(result.code, result.body)
}

fun installCounter(app: EnginePtr) {
    val counter = Counter()
    app.get("/") { ctx ->
        ctx.header("Content-Type", "text/html; charset=utf-8")
        ctx.string(200, "%s", counterPage())
    }
    val api = checkNotNull(app.group("/v1"))
    api.get("/menu") { it.reply(counter.menu()) }
    api.get("/orders") { it.reply(counter.orders()) }
    api.post("/orders") { ctx ->
        val input = NewOrder()
        ctx.reply(if (ctx.shouldBindJSON(input) == null) counter.create(input) else invalidJson())
    }
    api.patch("/orders/:id") { ctx ->
        val input = Change()
        ctx.reply(if (ctx.shouldBindJSON(input) == null) counter.advance(ctx.param("id"), input) else invalidJson())
    }
    api.delete("/orders/:id") { it.reply(counter.cancel(it.param("id"))) }
}
