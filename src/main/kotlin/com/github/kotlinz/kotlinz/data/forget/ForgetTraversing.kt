package com.github.kotlinz.kotlinz.data.forget

import com.github.kotlinz.kotlinz.K3
import com.github.kotlinz.kotlinz.data.const.Const
import com.github.kotlinz.kotlinz.data.const.ConstApplicative
import com.github.kotlinz.kotlinz.type.profunctor.Traversing
import com.github.kotlinz.kotlinz.type.profunctor.Wander

/** Traversing instance for [Forget]: combines the results for every focus with the [monoid]. */
interface ForgetTraversing<R>: Traversing<Forget.T, R>, ForgetStrong<R>, ForgetChoice<R> {
  override fun <S, T, A, B> wander(traversal: Wander<S, T, A, B>, v: K3<Forget.T, R, A, B>): Forget<R, S, T> {
    val forget = Forget.narrow(v)
    val applicative = ConstApplicative.from(monoid)
    return Forget { s -> Const.narrow(traversal.run(applicative, { a: A -> Const<R, B>(forget.run(a)) }, s)).value }
  }
}
