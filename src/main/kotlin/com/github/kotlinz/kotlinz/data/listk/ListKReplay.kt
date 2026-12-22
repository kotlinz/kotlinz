package com.github.kotlinz.kotlinz.data.listk

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.syntax.MonadScope
import com.github.kotlinz.kotlinz.syntax.ReplayHistory
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn
import kotlin.coroutines.startCoroutine

internal class ListKReplay<A> : MonadScope<ListK.T>, Continuation<A> {
  private val pending = ArrayDeque<ReplayHistory>()
  private val results = mutableListOf<A>()
  private lateinit var history: ReplayHistory
  private lateinit var values: Iterator<Any?>

  override val context = EmptyCoroutineContext

  fun run(block: suspend MonadScope<ListK.T>.() -> A): ListK<A> {
    pending.addLast(ReplayHistory.Empty)
    while (pending.isNotEmpty()) {
      history = pending.removeLast()
      values = history.iterator()
      block.startCoroutine(this, this)
    }
    return ListK(results)
  }

  override fun resumeWith(result: Result<A>) {
    results.add(result.getOrThrow())
  }

  @Suppress("UNCHECKED_CAST")
  override suspend fun <B> K1<ListK.T, B>.bind(): B {
    if (values.hasNext()) return values.next() as B
    return suspendCoroutineUninterceptedOrReturn {
      // Push siblings in reverse so the next replay explores the leftmost branch first.
      ListK.narrow(this).value.asReversed().forEach { pending.addLast(history.append(it)) }
      COROUTINE_SUSPENDED
    }
  }
}
