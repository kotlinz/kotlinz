package com.github.kotlinz.kotlinz.data.parser

import com.github.kotlinz.kotlinz.data.chain.Chain

internal class ParseDiagnostics {
  private var furthest: ParseError? = null

  fun record(error: ParseError?) {
    if (error == null) return
    val previous = furthest
    when {
      previous == null || error.position > previous.position -> furthest = error
      error.position == previous.position -> {
        val segments = previous.expected.snapshot() + error.expected.snapshot()
        furthest = ParseError(error.position, TiedExpectations(segments))
      }
    }
  }

  fun discardEclipsed(position: Int) {
    val error = furthest ?: return
    if (error.position < position || (error.position == position && error.expected.isEmpty())) {
      furthest = null
    }
  }

  fun <A> finish(result: ParseResult<A>): ParseResult<A> = when (result) {
    is ParseResult.Success -> {
      record(result.hint)
      success(result.value, result.position, furthest)
    }
    is ParseResult.Failure -> {
      record(result.error)
      ParseResult.Failure(checkNotNull(furthest))
    }
    is ParseResult.WorkLimitExceeded, is ParseResult.DepthLimitExceeded -> result
  }

  private fun Set<String>.snapshot(): Chain<List<String>> = when {
    this is TiedExpectations -> segments
    isEmpty() -> Chain.empty()
    else -> Chain.one(toList())
  }
}

internal fun <A> ParseResult<A>.materializeDiagnostics(): ParseResult<A> = when (this) {
  is ParseResult.Success -> hint?.materialize()?.let { copy(hint = it) } ?: this
  is ParseResult.Failure -> error.materialize()?.let { ParseResult.Failure(it) } ?: this
  is ParseResult.WorkLimitExceeded, is ParseResult.DepthLimitExceeded -> this
}

private fun ParseError.materialize(): ParseError? =
  (expected as? TiedExpectations)?.let { copy(expected = it.ordered) }

// Nested evaluators pass segments through to Parser.run before building an ordered set.
private class TiedExpectations(val segments: Chain<List<String>>): AbstractSet<String>() {
  val ordered: Set<String> by lazy {
    linkedSetOf<String>().also { expected -> segments.forEach { expected.addAll(it) } }
  }

  override fun isEmpty(): Boolean = segments.isEmpty()
  override val size: Int get() = ordered.size
  override fun iterator(): Iterator<String> = ordered.iterator()
}
