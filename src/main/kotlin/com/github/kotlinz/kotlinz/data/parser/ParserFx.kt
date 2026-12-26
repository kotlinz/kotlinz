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
  private val diagnostics = ParseDiagnostics()
  private val abort = BindAborted()

  fun run(block: suspend MonadScope<Parser.T>.() -> A): ParseResult<A> =
    ParseDepth.fx(position) { evaluate(block) }

  private fun evaluate(block: suspend MonadScope<Parser.T>.() -> A): ParseResult<A> {
    block.startCoroutine(this, this)
    while (true) {
      val bind = nextBind ?: break
      nextBind = null
      bind()
    }
    return diagnostics.finish(checkNotNull(result))
  }

  override fun resumeWith(result: Result<A>) {
    if (result.exceptionOrNull() === abort) return
    val value = result.getOrThrow()
    if (this.result == null) this.result = ParseResult.Success(value, position)
  }

  override suspend fun <B> K1<Parser.T, B>.bind(): B = suspendCoroutineUninterceptedOrReturn { continuation ->
    // A bind reached during unwinding must not start another parser.
    if (result != null) throw abort
    nextBind = evaluate@{
      val parsed = try {
        Parser.narrow(this).run(input, position)
      } catch (failure: Throwable) {
        continuation.resumeWithException(failure)
        return@evaluate
      }
      when (parsed) {
        is ParseResult.Failure, is ParseResult.WorkLimitExceeded, is ParseResult.DepthLimitExceeded -> {
          result = parsed
          continuation.resumeWithException(abort)
        }
        is ParseResult.Success -> {
          position = parsed.position
          diagnostics.record(parsed.hint)
          diagnostics.discardEclipsed(position)
          continuation.resume(parsed.value)
        }
      }
    }
    COROUTINE_SUSPENDED
  }

  private class BindAborted : Error(null, null, false, false)
}
