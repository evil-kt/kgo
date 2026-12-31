package web.counter

import gokotlin.GoTags
import kotlin.concurrent.atomics.AtomicReference

@GoTags("json")
class Drink(val sku: String, val name: String, val cents: Int)

private val drinks = listOf(
    Drink("coffee", "经典美式", 450),
    Drink("latte", "燕麦拿铁", 650),
    Drink("matcha", "抹茶鲜奶", 700),
    Drink("tea", "柠檬红茶", 350),
    Drink("berry", "草莓牛奶", 600),
    Drink("cocoa", "热可可", 550)
)

fun price(sku: String): Int? = drinks.firstOrNull { it.sku == sku }?.cents

@GoTags("json")
class Selection(var sku: String = "", var quantity: Int = 0)

@GoTags("json")
class NewOrder(var name: String = "", var items: List<Selection?> = emptyList())

@GoTags("json")
class Change(var status: String = "")

@GoTags("json")
class Line(val sku: String, val quantity: Int)

@GoTags("json")
class Ticket(val id: Int, val name: String, val items: List<Line>, val total: Int, val status: String)

@GoTags("json")
class Problem(val error: String)

class Reply(val code: Int, val body: Any)

fun invalidJson(): Reply = Reply(400, Problem("invalid_json"))

private class Queue(val next: Int, val tickets: List<Ticket>)

// The queue is per application. Never change an object that may still be
// in use by another request's JSON encoder.
class Counter {
    private val state = AtomicReference(Queue(1, emptyList()))

    fun menu(): Reply = Reply(200, drinks)
    fun orders(): Reply = Reply(200, state.load().tickets)

    fun create(input: NewOrder): Reply {
        val name = input.name.trim()
        if (name.length > 20) return Reply(422, Problem("invalid_name"))
        if (input.items.isEmpty() || input.items.size > drinks.size)
            return Reply(422, Problem("invalid_items"))
        val lines = mutableListOf<Line>()
        var total = 0
        for (item in input.items) {
            if (item == null) return Reply(422, Problem("invalid_items"))
            val cents = price(item.sku) ?: return Reply(422, Problem("unknown_sku"))
            if (item.quantity !in 1..99) return Reply(422, Problem("invalid_quantity"))
            if (lines.any { it.sku == item.sku }) return Reply(422, Problem("duplicate_sku"))
            lines.add(Line(item.sku, item.quantity))
            total += cents * item.quantity
        }
        while (true) {
            val old = state.load()
            if (old.tickets.size >= 100) return Reply(409, Problem("queue_full"))
            val ticket = Ticket(old.next, name, lines, total, "waiting")
            val next = Queue(old.next + 1, old.tickets + ticket)
            if (state.compareAndSet(old, next)) return Reply(201, ticket)
        }
    }

    fun advance(id: String, change: Change): Reply {
        val status = change.status
        if (status != "making" && status != "ready" && status != "done")
            return Reply(422, Problem("invalid_status"))
        return move(id, status)
    }

    fun cancel(id: String): Reply = move(id, "cancelled")

    private fun move(rawId: String, target: String): Reply {
        val id = rawId.toIntOrNull() ?: return Reply(400, Problem("invalid_id"))
        while (true) {
            val old = state.load()
            val ticket = old.tickets.firstOrNull { it.id == id }
                ?: return Reply(404, Problem("order_not_found"))
            val allowed = when (ticket.status) {
                "waiting" -> target == "making" || target == "cancelled"
                "making" -> target == "ready"
                "ready" -> target == "done"
                else -> false
            }
            if (!allowed) return Reply(409, Problem("invalid_transition"))
            val updated = Ticket(id, ticket.name, ticket.items, ticket.total, target)
            val tickets = if (target == "done" || target == "cancelled")
                old.tickets.filter { it.id != id }
            else
                old.tickets.map { if (it.id == id) updated else it }
            if (state.compareAndSet(old, Queue(old.next, tickets))) return Reply(200, updated)
        }
    }
}
