"""Synchronous invocation of common kotlin.coroutines entry points."""


def suspension(site):
    """Invoke a suspend wrapper using only kotlin-stdlib on each platform."""
    api, name = site.api, site.name
    kind = api.name
    if kind == "suspend":
        expression = f"{name} {{ 19 }}()"
    elif kind == "coroutineContext":
        expression = f"{name}().fold(0) {{ n, _ -> n + 1 }}"
    elif kind == "suspendCoroutine":
        expression = f"{name} {{ k -> k.resume(23) }}"
    elif kind == "suspendCoroutineUninterceptedOrReturn":
        expression = f"{name} {{ _ -> 29 }}"
    else:
        return None
    return f"""var answer: Int? = null
val block: suspend () -> Int = {{ {expression} }}
block.startCoroutine(Continuation<Int>(EmptyCoroutineContext) {{ answer = it.getOrThrow() }})
checkNotNull(answer).toString()"""


def continuation(site):
    """Inspect delivery, interceptor callbacks and context-key identity."""
    inputs = site.inputs
    lines = []
    if any(t.startswith("Continuation<") for t in inputs) or site.api.name == "Continuation":
        lines += [
            'var state = "pending"',
            'val record: (Result<Int>) -> Unit = { result ->',
            '    state = result.exceptionOrNull()?.message ?: result.getOrThrow().toString()',
            '}',
        ]
    if "ContinuationInterceptor" in inputs:
        lines.append('val interceptor = SampleInterceptor()')
    values = {
        "Continuation<Int>": "Continuation<Int>(EmptyCoroutineContext, record)",
        "Continuation<*>": "Continuation<Int>(EmptyCoroutineContext, record)",
        "ContinuationInterceptor": "interceptor",
        "CoroutineContext": "SampleContext()",
        "CoroutineContext.Element": "SampleContext()",
        "AbstractCoroutineContextElement": "SampleContext()",
        "CoroutineContext.Key<*>": "SampleContext.Key",
        "CoroutineContext.Key<CoroutineContext.Element>": "SampleContext.Key",
        "Result<Int>": "Result.success(2)",
        "(Result<Int>) -> Unit": "record",
        "Int": "7",
        "Throwable": 'IllegalArgumentException("failed")',
        "(suspend () -> Int)": "{ 11 }",
        "(suspend Int.() -> Int)": "{ this + 6 }",
    }
    for i, t in enumerate(inputs):
        if t not in values:
            return None
        lines.append(f"val a{i}: {t} = {values[t]}")
    arguments = ", ".join("a" + str(i) for i in range(len(inputs)))
    call = f"{site.name}({arguments})"
    if site.result == "Continuation<Int>":
        lines += [f"val res = {call}", 'res.resume(17)', 'state']
    elif site.result == "Continuation<Unit>":
        lines += [f"val res = {call}", 'check(state == "pending")', 'res.resume(Unit)', 'state']
    elif site.result == "Unit" and "ContinuationInterceptor" in inputs:
        lines += [call, 'interceptor.releases.toString()']
    elif site.result == "Unit" and "Continuation<Int>" in inputs:
        lines += [call, 'state']
    elif site.result == "CoroutineContext":
        lines += [f"val result = {call}", 'result.fold(0) { n, _ -> n + 1 }.toString()']
    elif site.result == "CoroutineContext.Element?":
        lines += [f"val result = {call}", '(result === a0).toString() + (result == null)']
    elif site.result == "CoroutineContext.Key<*>":
        lines += [f"val result = {call}", '(result == SampleContext.Key).toString()']
    elif site.api.name == "startCoroutineUninterceptedOrReturn":
        lines += [f"val result = {call}", 'result.toString() + state']
    else:
        return None
    return "\n".join(lines)
