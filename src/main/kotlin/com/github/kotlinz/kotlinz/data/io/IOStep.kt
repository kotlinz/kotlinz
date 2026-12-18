package com.github.kotlinz.kotlinz.data.io

import com.github.kotlinz.kotlinz.K1

internal sealed interface IOStep<A> {
  class Delay<A>(val run: () -> A): IOStep<A>
  class Defer<A>(val next: () -> K1<IO.T, A>): IOStep<A>

  sealed interface Frame<A>: IOStep<A> {
    val source: K1<IO.T, *>
  }

  class Bind<A, B>(override val source: K1<IO.T, A>, val next: (A) -> K1<IO.T, B>): Frame<B>
  class Recover<A>(override val source: K1<IO.T, A>, val handler: (Throwable) -> K1<IO.T, A>): Frame<A>
}

// Each bind consumes its own source's result. Only the heterogeneous stack erases that type.
@Suppress("UNCHECKED_CAST")
internal fun <A> IOStep<A>.runLoop(): A {
  val stack = ArrayDeque<IOStep.Frame<*>>()
  var current: IOStep<*> = this
  while (true) {
    current = try {
      when (val step = current) {
        is IOStep.Frame -> {
          stack.addLast(step)
          IO.narrow(step.source).step
        }
        is IOStep.Defer -> IO.narrow(step.next()).step
        is IOStep.Delay -> {
          val value = step.run()
          val bind = stack.popUntil<IOStep.Bind<*, *>>() ?: return value as A
          IO.narrow((bind as IOStep.Bind<Any?, *>).next(value)).step
        }
      }
    } catch (error: Throwable) {
      val recovery = stack.popUntil<IOStep.Recover<*>>() ?: throw error
      // Run the callback inside the next iteration so only outer handlers see its failures.
      IOStep.Defer { recovery.handler(error) }
    }
  }
}

private inline fun <reified F : IOStep.Frame<*>> ArrayDeque<IOStep.Frame<*>>.popUntil(): F? {
  while (isNotEmpty()) {
    val frame = removeLast()
    if (frame is F) return frame
  }
  return null
}
