package com.github.kotlinz.kotlinz.data.parser

internal fun satisfyParser(expected: String, predicate: (Char) -> Boolean): Parser<Char> = Parser { input, position ->
  input.getOrNull(position)?.takeIf(predicate)?.let { ParseResult.Success(it, position + 1) } ?: failure(position, expected)
}

internal fun stringParser(s: String): Parser<String> {
  val expected by lazy { "\"$s\"" }
  return Parser.withWork { input, position, work ->
    if (position < 0 || position > input.length - s.length) return@withWork failure(position, expected)
    for (index in s.indices) {
      val offset = position + index
      work.charge(offset)?.let { return@withWork it }
      if (input[offset] != s[index]) return@withWork failure(position, expected)
    }
    ParseResult.Success(s, position + s.length)
  }
}

internal fun eofParser(): Parser<Unit> = Parser { input, position ->
  if (position == input.length) ParseResult.Success(Unit, position) else failure(position, "end of input")
}

internal fun <A> deferParser(f: () -> Parser<A>): Parser<A> {
  val parser by lazy(f)
  return Parser { input, position ->
    val depth = deferredDepth.get() ?: 0
    if (depth >= maxDeferredDepth) return@Parser ParseResult.DepthLimitExceeded(position, maxDeferredDepth)
    withDeferredDepth(depth + 1) { parser.run(input, position) }
  }
}

internal fun <A> withFreshDeferredDepth(parse: () -> A): A = withDeferredDepth(0, parse)

internal fun <A> withParseDepth(parse: () -> ParseResult<A>): ParseResult<A> {
  val previous = parseDepth.get() ?: 0
  if (previous >= maxParseDepth) return ParseResult.DepthLimitExceeded(0, maxParseDepth)
  parseDepth.set(previous + 1)
  return try {
    parse()
  } finally {
    if (previous == 0) parseDepth.remove() else parseDepth.set(previous)
  }
}

private const val maxParseDepth = 8
private val parseDepth = ThreadLocal<Int>()

private const val maxDeferredDepth = 64
private val deferredDepth = ThreadLocal<Int>()

private inline fun <A> withDeferredDepth(depth: Int, parse: () -> A): A {
  val previous = deferredDepth.get()
  deferredDepth.set(depth)
  try {
    return parse()
  } finally {
    if (previous == null) deferredDepth.remove() else deferredDepth.set(previous)
  }
}

internal fun <A> manyParser(p: Parser<A>): Parser<List<A>> = Parser { input, position ->
  val values = mutableListOf<A>()
  val diagnostics = RepetitionDiagnostics()
  var offset = position
  while (true) {
    when (val result = p.run(input, offset)) {
      is ParseResult.WorkLimitExceeded, is ParseResult.DepthLimitExceeded -> return@Parser result
      is ParseResult.Failure -> {
        diagnostics.add(result.error)
        break
      }
      is ParseResult.Success -> {
        diagnostics.add(result.hint)
        if (result.position <= offset) break
        values.add(result.value)
        offset = result.position
      }
    }
  }
  success(values, offset, diagnostics.hint())
}

internal fun <A> relabel(result: ParseResult<A>, start: Int, name: String): ParseResult<A> {
  val labelled = ParseError(start, setOfNotNull(name.ifEmpty { null }))
  return when (result) {
    is ParseResult.Failure -> if (result.error.position == start) ParseResult.Failure(labelled) else result
    is ParseResult.Success -> if (result.hint?.position == start) success(result.value, result.position, labelled) else result
    is ParseResult.WorkLimitExceeded, is ParseResult.DepthLimitExceeded -> result
  }
}

private class RepetitionDiagnostics {
  private var position = Int.MIN_VALUE
  private val errors = mutableListOf<ParseError>()

  fun add(error: ParseError?) {
    if (error == null || error.position < position) return
    if (error.position > position) {
      position = error.position
      errors.clear()
    }
    errors.add(error)
  }

  // Later attempts may mutate the expectation sets supplied by earlier attempts.
  fun hint(): ParseError? = when (errors.size) {
    0 -> null
    1 -> errors.single()
    else -> ParseError(position, errors.flatMapTo(linkedSetOf()) { it.expected })
  }
}
