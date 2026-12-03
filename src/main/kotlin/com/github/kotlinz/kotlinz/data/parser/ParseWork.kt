package com.github.kotlinz.kotlinz.data.parser

internal class ParseWork private constructor(private val limit: Int) {
  fun <A> run(position: Int, parse: () -> ParseResult<A>): ParseResult<A> {
    if (remaining == 0) return ParseResult.WorkLimitExceeded(position, limit)
    remaining--
    return parse()
  }

  companion object {
    fun <A> withLimit(limit: Int, parse: (ParseWork) -> ParseResult<A>): ParseResult<A> {
      require(limit >= 0) { "Parser work limit must be nonnegative" }
      val active = current.get()
      if (active != null) return parse(active)

      val work = ParseWork(limit)
      current.set(work)
      return try {
        parse(work)
      } finally {
        current.remove()
      }
    }

    private val current = ThreadLocal<ParseWork>()
  }

  private var remaining = limit
}
