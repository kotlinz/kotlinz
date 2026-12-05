package com.github.kotlinz.kotlinz.type.monad

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.applicative.Alternative

/**
 * A monad that is also an [Alternative], supporting failure and choice.
 *
 * Laws (in addition to the Alternative laws):
 * - Left zero: `bind(f, mzero()) == mzero()`
 * - Right zero: `bind({ mzero() }, m)` is equivalent to `mzero()` under the instance's result
 *   equivalence. This means both computations produce no successful results. Instance documentation
 *   may specify observable differences, such as failure diagnostics or effects from evaluating `m`.
 *   Replacing the bind with `mzero()` requires equivalence of the whole computation.
 *
 * @see com.github.kotlinz.kotlinz.type.applicative.Alternative
 */
interface MonadPlus<T>: Monad<T>, Alternative<T> {
  /** The failing computation; defaults to [empty]. */
  fun <A> mzero(): K1<T, A> = empty()
  /** Combines two computations; defaults to [orElse]. */
  fun <A> mplus(m1: K1<T, A>, m2: K1<T, A>): K1<T, A> = orElse(m1, m2)
}
