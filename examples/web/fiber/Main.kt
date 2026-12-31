package main

import go.github.com.gofiber.fiber.v3.AppPtr
import go.github.com.gofiber.fiber.v3.Handler
import go.github.com.gofiber.fiber.v3.new
import go.os.getenv
import gokotlin.GoTags
import web.counter.Problem

@GoTags("json")
class TextInput(var text: String = "")

@GoTags("json")
class Greeting(val message: String)

@GoTags("json")
class Summary(val words: Int, val unique: Int, val longest: String)

fun textService(): AppPtr {
    val app = checkNotNull(new())
    val stamp: Handler = { ctx ->
        ctx.set("X-Service", "text")
        ctx.next()
    }
    val greet: Handler = { ctx ->
        val prefix = ctx.query("prefix", "Hello")
        ctx.json(Greeting("$prefix, ${ctx.params("name")}!"))
    }
    val analyze: Handler = { ctx ->
        val input = TextInput()
        when {
            checkNotNull(ctx.bind()).json(input) != null -> {
                ctx.status(400)
                ctx.json(Problem("invalid_json"))
            }
            input.text.isBlank() -> {
                ctx.status(422)
                ctx.json(Problem("empty_text"))
            }
            else -> {
                val words = input.text.trim().lowercase().split(Regex("\\s+"))
                ctx.json(Summary(words.size, words.distinct().size, words.maxBy { it.length }))
            }
        }
    }
    app.use(stamp)
    app.get("/v1/greet/:name", greet)
    app.post("/v1/analyze", analyze)
    installCounter(app)
    return app
}

fun main() {
    val port = getenv("PORT").ifEmpty { "8092" }
    textService().listenOrThrow("127.0.0.1:$port")
}
