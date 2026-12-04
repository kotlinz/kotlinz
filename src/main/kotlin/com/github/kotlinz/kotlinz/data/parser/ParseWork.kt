package com.github.kotlinz.kotlinz.data.parser

internal class ParseWork private constructor(private val limit: Int, private val enclosing: ParseWork?) {
  fun <A> run(position: Int, parse: () -> ParseResult<A>): ParseResult<A> {
    var budget: ParseWork? = this
    while (budget != null) {
      if (budget.remaining == 0) return ParseResult.WorkLimitExceeded(position, budget.limit)
      budget = budget.enclosing
    }
    budget = this
    while (budget != null) {
      budget.remaining--
      budget = budget.enclosing
    }
    return parse()
  }

  companion object {
    fun <A> withDefaultLimit(parse: (ParseWork) -> ParseResult<A>): ParseResult<A> =
      current.get()?.let(parse) ?: withLimit(Parser.defaultWorkLimit, parse)

    fun <A> withLimit(limit: Int, parse: (ParseWork) -> ParseResult<A>): ParseResult<A> {
      require(limit >= 0) { "Parser work limit must be nonnegative" }
      val active = current.get()
      val work = ParseWork(limit, active)
      current.set(work)
      return try {
        parse(work)
      } finally {
        if (active == null) current.remove() else current.set(active)
      }
    }

    private val current = ThreadLocal<ParseWork>()
  }

  private var remaining = limit
}
