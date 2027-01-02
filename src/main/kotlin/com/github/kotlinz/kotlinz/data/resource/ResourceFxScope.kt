package com.github.kotlinz.kotlinz.data.resource

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.syntax.MonadScope
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn
import kotlin.coroutines.startCoroutine

internal sealed interface Acquisition<A> {
  class Step<A>(val acquire: (ArrayDeque<IO<Unit>>) -> A) : Acquisition<A>
  class Bind<A, B>(val source: Acquisition<A>, val next: (A) -> Acquisition<B>) : Acquisition<B>
  class Fx<A>(val block: suspend MonadScope<Resource.T>.() -> A) : Acquisition<A>
  class Completed(val result: Result<Any?>) : Acquisition<Any?>
}

internal class ResourceFxScope(private val releases: ArrayDeque<IO<Unit>>) : MonadScope<Resource.T>, Continuation<Any?> {
  override val context = EmptyCoroutineContext
  private val pending = ArrayDeque<(Result<Any?>) -> Unit>()
  private lateinit var current: Acquisition<*>

  @Suppress("UNCHECKED_CAST")
  fun <A> run(acquisition: Acquisition<A>): A {
    current = acquisition
    while (true) {
      val step = current
      if (step is Acquisition.Completed && pending.isEmpty()) return step.result.getOrThrow() as A
      try {
        advance(step)
      } catch (failure: Throwable) {
        resumeWith(Result.failure(failure))
      }
    }
  }

  override fun resumeWith(result: Result<Any?>) {
    current = Acquisition.Completed(result)
  }

  @Suppress("UNCHECKED_CAST")
  override suspend fun <A> K1<Resource.T, A>.bind(): A = suspendCoroutineUninterceptedOrReturn { continuation ->
    current = Resource.narrow(this).acquisition
    val checkpoint = releases.size
    pending.addLast { result ->
      result.exceptionOrNull()?.let { failure ->
        releaseAll(List(releases.size - checkpoint) { releases.removeFirst() }, failure)
      }
      continuation.resumeWith(result as Result<A>)
    }
    COROUTINE_SUSPENDED
  }

  @Suppress("UNCHECKED_CAST")
  private fun advance(step: Acquisition<*>) {
    when (step) {
      is Acquisition.Bind<*, *> -> {
        // Ordinary binds skip failures, leaving them for the nearest suspended fx bind.
        val next = (step as Acquisition.Bind<Any?, *>).next
        pending.addLast { result -> result.onSuccess { current = next(it) } }
        current = step.source
      }
      is Acquisition.Step -> resumeWith(Result.success(step.acquire(releases)))
      is Acquisition.Fx -> step.block.startCoroutine(this, this)
      is Acquisition.Completed -> pending.removeLast()(step.result)
    }
  }
}
