package main

import go.github.com.gofiber.fiber.v3.AppPtr
import go.github.com.gofiber.fiber.v3.Ctx
import go.github.com.gofiber.fiber.v3.Handler
import web.counter.*

private fun Ctx.reply(result: Reply): GoError? {
    set("Cache-Control", "no-store")
    status(result.code)
    return json(result.body)
}

fun installCounter(app: AppPtr) {
    val counter = Counter()
    val page: Handler = { ctx ->
        ctx.set("Content-Type", "text/html; charset=utf-8")
        ctx.sendString(counterPage())
    }
    val menu: Handler = { it.reply(counter.menu()) }
    val orders: Handler = { it.reply(counter.orders()) }
    val create: Handler = { ctx ->
        val input = NewOrder()
        ctx.reply(if (checkNotNull(ctx.bind()).json(input) == null) counter.create(input) else invalidJson())
    }
    val advance: Handler = { ctx ->
        val input = Change()
        ctx.reply(if (checkNotNull(ctx.bind()).json(input) == null) counter.advance(ctx.params("id"), input) else invalidJson())
    }
    val cancel: Handler = { it.reply(counter.cancel(it.params("id"))) }
    app.get("/", page)
    app.get("/v1/menu", menu)
    app.get("/v1/orders", orders)
    app.post("/v1/orders", create)
    app.patch("/v1/orders/:id", advance)
    app.delete("/v1/orders/:id", cancel)
}
