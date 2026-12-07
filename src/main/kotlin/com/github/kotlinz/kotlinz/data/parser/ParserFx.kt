package com.github.kotlinz.kotlinz.data.parser

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.syntax.MonadScope
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.startCoroutine

internal class ParserFx<A>(
  private val input: String,
  private var position: Int
) : MonadScope<Parser.T>, Continuation<A> {
  override val context = EmptyCoroutineContext

  private var nextBind: (() -> Unit)? = null
  private var result: ParseResult<A>? = null
  private val furthestHints = mutableListOf<ParseError>()

  fun run(block: suspend MonadScope<Parser.T>.() -> A): ParseResult<A> {
    block.startCoroutine(this, this)
    while (true) {
      val bind = nextBind ?: break
      nextBind = null
      bind()
    }
    return when (val parsed = checkNotNull(result)) {
      is ParseResult.Success -> success(parsed.value, parsed.position, mergeDiagnostics(parsed.hint))
      is ParseResult.Failure -> ParseResult.Failure(mergeDiagnostics(parsed.error) ?: parsed.error)
      is ParseResult.WorkLimitExceeded -> parsed
    }
  }

  override fun resumeWith(result: Result<A>) {
    if (result.exceptionOrNull() is BindAborted) return
    val value = result.getOrThrow()
    if (this.result == null) this.result = ParseResult.Success(value, position)
  }

  override suspend fun <B> K1<Parser.T, B>.bind(): B = suspendCoroutineUninterceptedOrReturn { continuation ->
    // A bind reached during unwinding must not start another parser.
    if (result != null) throw BindAborted()
    nextBind = evaluate@{
      val parsed = try {
        Parser.narrow(this).run(input, position)
      } catch (failure: Throwable) {
        continuation.resumeWithException(failure)
        return@evaluate
      }
      when (parsed) {
        is ParseResult.Failure, is ParseResult.WorkLimitExceeded -> {
          result = parsed
          continuation.resumeWithException(BindAborted())
        }
        is ParseResult.Success -> {
          position = parsed.position
          parsed.hint?.let(::recordHint)
          continuation.resume(parsed.value)
        }
      }
    }
    COROUTINE_SUSPENDED
  }

  private class BindAborted : Error(null, null, false, false)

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
