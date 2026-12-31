package main

import go.github.com.gin_gonic.gin.EnginePtr
import go.github.com.gin_gonic.gin.new
import go.github.com.gin_gonic.gin.setMode
import go.os.getenv
import gokotlin.GoTags
import web.counter.Problem
import web.counter.price

@GoTags("json")
class Order(var quantity: Int = 0)

@GoTags("json")
class Price(val sku: String, val cents: Int)

@GoTags("json")
class Quote(val sku: String, val quantity: Int, val total: Int)

fun catalog(): EnginePtr {
    setMode("release")
    val app = checkNotNull(new())
    app.use { ctx ->
        ctx.header("X-Service", "catalog")
        ctx.next()
    }
    val api = checkNotNull(app.group("/v1"))
    api.get("/prices/:sku") { ctx ->
        val sku = ctx.param("sku")
        val cents = price(sku)
        if (cents == null) ctx.json(404, Problem("unknown_sku"))
        else ctx.json(200, Price(sku, cents))
    }
    api.post("/quotes/:sku") { ctx ->
        val sku = ctx.param("sku")
        val cents = price(sku)
        val order = Order()
        when {
            cents == null -> ctx.json(404, Problem("unknown_sku"))
            ctx.shouldBindJSON(order) != null -> ctx.json(400, Problem("invalid_json"))
            order.quantity !in 1..100 -> ctx.json(422, Problem("invalid_quantity"))
            else -> ctx.json(200, Quote(sku, order.quantity, cents * order.quantity))
        }
    }
    installCounter(app)
    return app
}

fun main() {
    val port = getenv("PORT").ifEmpty { "8091" }
    catalog().runOrThrow("127.0.0.1:$port")
}
