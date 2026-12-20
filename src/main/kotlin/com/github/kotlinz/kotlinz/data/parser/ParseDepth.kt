package com.github.kotlinz.kotlinz.data.parser

internal object ParseDepth {
  private val publicCalls = DepthGuard(8)
  private val deferred = DepthGuard(64)
  private val fx = DepthGuard(96)

  fun <A> parse(block: () -> ParseResult<A>): ParseResult<A> =
    publicCalls.enter(0) { deferred.reset(block) }

  fun <A> defer(position: Int, block: () -> ParseResult<A>): ParseResult<A> =
    deferred.enter(position, block)

  fun <A> fx(position: Int, block: () -> ParseResult<A>): ParseResult<A> =
    fx.enter(position, block)
}

private class DepthGuard(private val limit: Int) {
  private val depth = ThreadLocal<Int>()

  inline fun <A> enter(position: Int, block: () -> ParseResult<A>): ParseResult<A> {
    val previous = depth.get()
    val current = previous ?: 0
    if (current >= limit) return ParseResult.DepthLimitExceeded(position, limit)
    return withDepth(previous, current + 1, block)
  }

  inline fun <A> reset(block: () -> A): A = withDepth(depth.get(), 0, block)

  private inline fun <A> withDepth(previous: Int?, next: Int, block: () -> A): A {
    depth.set(next)
    return try {
      block()
    } finally {
      if (previous == null) depth.remove() else depth.set(previous)
    }
  }
}
