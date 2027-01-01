package com.github.kotlinz.kotlinz.data.const

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.data.monoidof.specializedReduction
import com.github.kotlinz.kotlinz.type.applicative.Selective
import com.github.kotlinz.kotlinz.type.transformation.NaturalTransformation

private val ignoreResults = ConstSelective.from(MonoidOf(Unit) { _, _ -> })

// Both free interpreters translate instructions in concatenation order, including possible branches.
internal fun <F, M> collectConcatenation(
  type: Class<M>,
  nt: NaturalTransformation<F, K1<Const.T, M>>,
  fold: (NaturalTransformation<F, K1<Const.T, Unit>>, Selective<K1<Const.T, Unit>>) -> K1<K1<Const.T, Unit>, *>
): M? = specializedReduction(type)?.reduce { append ->
  val _ = fold(nt.collect(append), ignoreResults)
}

private fun <F, M> NaturalTransformation<F, K1<Const.T, M>>.collect(append: (M) -> Unit) =
  object : NaturalTransformation<F, K1<Const.T, Unit>> {
    override fun <A> invoke(fa: K1<F, A>): Const<Unit, A> {
      append(Const.narrow(this@collect(fa)).value)
      return Const(Unit)
    }
  }
