package com.github.kotlinz.kotlinz.data.parser

internal class ParseDiagnostics {
  private var furthest: ParseError? = null
  private var tiedExpectations: LinkedHashSet<String>? = null

  fun record(error: ParseError?) {
    if (error == null) return
    val previous = furthest
    when {
      previous == null || error.position > previous.position -> {
        furthest = error
        tiedExpectations = null
      }
      error.position == previous.position -> {
        val expected = tiedExpectations ?: previous.expected.toCollection(linkedSetOf()).also {
          tiedExpectations = it
          furthest = ParseError(error.position, it)
        }
        expected.addAll(error.expected)
      }
    }
  }

  fun discardEclipsed(position: Int) {
    val error = furthest ?: return
    if (error.position < position || (error.position == position && error.expected.isEmpty())) {
      furthest = null
      tiedExpectations = null
    }
  }

  fun <A> finish(result: ParseResult<A>): ParseResult<A> = when (result) {
    is ParseResult.Success -> success(result.value, result.position, furthest)
    is ParseResult.Failure -> {
      record(result.error)
      ParseResult.Failure(checkNotNull(furthest))
    }
    is ParseResult.WorkLimitExceeded -> result
  }
}
