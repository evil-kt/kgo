package main

import go.github.com.gofiber.fiber.v3.AppPtr
import go.github.com.gofiber.fiber.v3.Handler
import go.github.com.gofiber.fiber.v3.getReqHeader
import go.github.com.gofiber.fiber.v3.new
import go.github.com.gofiber.fiber.v3.params
import go.github.com.gofiber.fiber.v3.query
import go.github.com.gofiber.utils.v2.cutByte
import go.github.com.gofiber.utils.v2.equalFold
import go.github.com.gofiber.utils.v2.splitHostPort
import go.github.com.gofiber.utils.v2.trimSpace
import kotlin.go.GoInt32
import kotlin.go.GoSlice
import kotlin.go.GoUInt32
import kotlin.go.asGoSlice

// Use the generic package functions, not the string-valued Ctx methods.
fun typedParameters(): AppPtr {
    val app = checkNotNull(new())
    val handler: Handler = { ctx ->
        val id = params<Long>(ctx, "id")
        val page = query<Int>(ctx, "page", 1)
        val enabled = query(ctx, "enabled", false)
        val weight: Double = getReqHeader(ctx, "X-Weight", 1.5)
        val tag = query<GoSlice<UByte>>(ctx, "tag").decodeToString()
        ctx.sendString("$id:$page:$enabled:$weight:$tag")
    }
    val widths: Handler = { ctx ->
        // Exercise every alternative in Fiber's GenericType, including the
        // two integer widths that cannot be represented by Int and UInt.
        check(query<Byte>(ctx, "n").toInt() == 42)
        check(query<Short>(ctx, "n").toInt() == 42)
        check(query<Int>(ctx, "n") == 42)
        check(query<GoInt32>(ctx, "n").toInt() == 42)
        check(query<Long>(ctx, "n") == 42L)
        check(query<UByte>(ctx, "n").toInt() == 42)
        check(query<UShort>(ctx, "n").toInt() == 42)
        check(query<UInt>(ctx, "n") == 42u)
        check(query<GoUInt32>(ctx, "n").toUInt() == 42u)
        check(query<ULong>(ctx, "n") == 42uL)
        check(query<Float>(ctx, "n") == 42f && query<Double>(ctx, "n") == 42.0)
        check(query<Boolean>(ctx, "enabled"))
        check(query<String>(ctx, "n") == "42")
        check(query<GoSlice<UByte>>(ctx, "n").decodeToString() == "42")
        ctx.sendString("ok")
    }
    app.get("/widths", widths)
    app.get("/items/:id", handler)
    return app
}

// The public functions in utils refer to its private byteSeq constraint.
fun checkByteSequences() {
    val (host, port, ok) = splitHostPort("localhost:8091")
    check(ok && host == "localhost" && port == "8091")
    val raw = "  First:second ".encodeToByteArray().asGoSlice()
    val (left, right, found) = cutByte(trimSpace(raw), 58u)
    check(found && left.decodeToString() == "First" && right.decodeToString() == "second")
    check(equalFold("FiBeR", "fiber"))
}
