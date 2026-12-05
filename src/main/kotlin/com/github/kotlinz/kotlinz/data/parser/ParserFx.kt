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
  private val hints = mutableListOf<ParseError>()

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
          parsed.hint?.let(hints::add)
          continuation.resume(parsed.value)
          null
        }
      }
    }
    COROUTINE_SUSPENDED
  }

  private fun mergeDiagnostics(terminal: ParseError?): ParseError? {
    val diagnostics = hints.asSequence() + listOfNotNull(terminal)
    val furthest = diagnostics.maxByOrNull { it.position } ?: return null
    val tied = diagnostics.filter { it.position == furthest.position }.iterator()
    val first = tied.next()
    if (!tied.hasNext()) return first

    val expected = linkedSetOf<String>().apply {
      addAll(first.expected)
      tied.forEach { addAll(it.expected) }
    }
    return ParseError(first.position, expected)
  }
}
