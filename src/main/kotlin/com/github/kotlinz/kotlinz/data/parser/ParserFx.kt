package com.github.kotlinz.kotlinz.data.parser

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.syntax.MonadScope
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn
import kotlin.coroutines.resume
import kotlin.coroutines.startCoroutine

internal class ParserFx<A>(
  private val input: String,
  private var position: Int
) : MonadScope<Parser.T>, Continuation<A> {
  override val context = EmptyCoroutineContext

  private var nextBind: (() -> ParseResult<Nothing>?)? = null
  private lateinit var result: ParseResult<A>
  private val furthestHints = mutableListOf<ParseError>()

  fun run(block: suspend MonadScope<Parser.T>.() -> A): ParseResult<A> {
    block.startCoroutine(this, this)
    while (true) {
      val bind = nextBind ?: break
      nextBind = null
      val stopped = bind()
      if (stopped != null) {
        result = stopped
        break
      }
    }
    return when (val parsed = result) {
      is ParseResult.Success -> success(parsed.value, parsed.position, mergeDiagnostics(parsed.hint))
      is ParseResult.Failure -> ParseResult.Failure(mergeDiagnostics(parsed.error) ?: parsed.error)
      is ParseResult.WorkLimitExceeded -> parsed
    }
  }

  override fun resumeWith(result: Result<A>) {
    this.result = ParseResult.Success(result.getOrThrow(), position)
  }

  override suspend fun <B> K1<Parser.T, B>.bind(): B = suspendCoroutineUninterceptedOrReturn { continuation ->
    nextBind = {
      when (val parsed = Parser.narrow(this).run(input, position)) {
        is ParseResult.Failure, is ParseResult.WorkLimitExceeded -> parsed
        is ParseResult.Success -> {
          position = parsed.position
          parsed.hint?.let(::recordHint)
          continuation.resume(parsed.value)
          null
        }
      }
    }
    COROUTINE_SUSPENDED
  }

  private fun recordHint(hint: ParseError) {
    val furthest = furthestHints.firstOrNull()?.position
    if (furthest != null && hint.position < furthest) return
    if (furthest != null && hint.position > furthest) furthestHints.clear()
    furthestHints.add(hint)
  }

  private fun mergeDiagnostics(terminal: ParseError?): ParseError? {
    terminal?.let(::recordHint)
    val first = furthestHints.firstOrNull() ?: return null
    if (furthestHints.size == 1) return first
    val expected = linkedSetOf<String>().apply {
      furthestHints.forEach { addAll(it.expected) }
    }
    return ParseError(first.position, expected)
  }
}
