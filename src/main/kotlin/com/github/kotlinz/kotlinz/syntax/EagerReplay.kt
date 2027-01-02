package com.github.kotlinz.kotlinz.syntax

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.monad.Monad
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn
import kotlin.coroutines.startCoroutine

// Requires an eager monad whose fmap visits every branch in bind order.
internal fun <T, A> Monad<T>.fxEagerReplay(block: suspend MonadScope<T>.() -> A): K1<T, A> {
  val pending = ArrayDeque<() -> Unit>()
  val root = EagerReplay(this, block, ReplayHistory.Empty, pending)
  root.start()
  while (pending.isNotEmpty()) {
    pending.removeLast().invoke()
  }
  return root.result
}

private class EagerReplay<T, A>(
  private val monad: Monad<T>,
  private val block: suspend MonadScope<T>.() -> A,
  private val history: ReplayHistory,
  private val pending: ArrayDeque<() -> Unit>
) : MonadScope<T>, Continuation<A> {
  private val values = history.iterator()
  lateinit var result: K1<T, A>
    private set

  override val context = EmptyCoroutineContext

  fun start() = block.startCoroutine(this, this)

  override fun resumeWith(result: Result<A>) {
    this.result = monad.pure(result.getOrThrow())
  }

  @Suppress("UNCHECKED_CAST")
  override suspend fun <B> K1<T, B>.bind(): B {
    if (values.hasNext()) return values.next() as B
    return suspendCoroutineUninterceptedOrReturn {
      val children = mutableListOf<EagerReplay<T, A>>()
      val branches = monad.fmap({ value: B ->
        EagerReplay(monad, block, history.append(value), pending).also { children.add(it) }
      }, this)
      // Run children left to right before grafting their results into the original shape.
      pending.addLast { result = monad.bind({ it.result }, branches) }
      children.asReversed().forEach { pending.addLast(it::start) }
      COROUTINE_SUSPENDED
    }
  }
}
