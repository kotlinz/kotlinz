package com.github.kotlinz.kotlinz.data.function

import com.github.kotlinz.kotlinz.K3
import com.github.kotlinz.kotlinz.type.category.Compose

/** Composition (semigroupoid) instance for [Function1]. */
interface Function1Compose: Compose<Function1.T, Unit> {
  override fun <A, B, C> compose(f: K3<Function1.T, Unit, B, C>, g: K3<Function1.T, Unit, A, B>): Function1<A, C> =
    Function1(Composition(Function1.narrow(g).run, Function1.narrow(f).run))
}

private class Composition<A, B, C>(
  private val first: (A) -> B,
  private val second: (B) -> C
): (A) -> C {
  // Each node pairs matching types at construction. Only the traversal erases them.
  @Suppress("UNCHECKED_CAST")
  override fun invoke(input: A): C {
    val pending = ArrayDeque<kotlin.Function1<*, *>>()
    pending.addLast(this)
    var value: Any? = input
    while (pending.isNotEmpty()) {
      val step = pending.removeLast()
      if (step is Composition<*, *, *>) {
        pending.addLast(step.second)
        pending.addLast(step.first)
      } else {
        value = (step as (Any?) -> Any?)(value)
      }
    }
    return value as C
  }
}
