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

  fun <A> finish(result: ParseResult<A>, materialize: Boolean = true): ParseResult<A> = when (result) {
    is ParseResult.Success -> success(result.value, result.position, furthest).let {
      if (materialize) it.copy(hint = it.hint?.materialize()) else it
    }
    is ParseResult.Failure -> {
      record(result.error)
      val error = checkNotNull(furthest)
      ParseResult.Failure(if (materialize) error.materialize() else error)
    }
    is ParseResult.WorkLimitExceeded, is ParseResult.DepthLimitExceeded -> result
  }

  private fun ParseError.materialize(): ParseError =
    (expected as? TiedExpectations)?.let { copy(expected = it.ordered) } ?: this

  private fun Set<String>.snapshot(): Chain<List<String>> = when {
    this is TiedExpectations -> segments
    isEmpty() -> Chain.empty()
    else -> Chain.one(toList())
  }
}

// Bind scopes pass these segments internally. Only the returned result needs an ordered set.
private class TiedExpectations(val segments: Chain<List<String>>): AbstractSet<String>() {
  val ordered: Set<String> by lazy {
    linkedSetOf<String>().also { expected -> segments.forEach { expected.addAll(it) } }
  }

  override fun isEmpty(): Boolean = segments.isEmpty()
  override val size: Int get() = ordered.size
  override fun iterator(): Iterator<String> = ordered.iterator()
}
