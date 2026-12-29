package com.github.kotlinz.kotlinz.data.const

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.MultisetMonoid
import com.github.kotlinz.kotlinz.data.monoid.SetMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.applicative.Selective
import com.github.kotlinz.kotlinz.type.transformation.NaturalTransformation

private val ignoreResults = ConstSelective.from(MonoidOf(Unit) { _, _ -> })

// Both free interpreters translate instructions in concatenation order, including possible branches.
internal fun <F, M> collectConcatenation(
  type: Class<M>,
  nt: NaturalTransformation<F, K1<Const.T, M>>,
  fold: (NaturalTransformation<F, K1<Const.T, Unit>>, Selective<K1<Const.T, Unit>>) -> K1<K1<Const.T, Unit>, *>
): M? = when (type) {
  StringMonoid::class.java -> type.cast(StringMonoid(buildString {
    val _ = fold(nt.collect { append((it as StringMonoid).value) }, ignoreResults)
  }))
  ListMonoid::class.java -> type.cast(ListMonoid(buildList<Any?> {
    val _ = fold(nt.collect { addAll((it as ListMonoid).value) }, ignoreResults)
  }))
  SetMonoid::class.java -> {
    val elements = LinkedHashSet<Any?>()
    val _ = fold(nt.collect { elements.addAll((it as SetMonoid<*>).value) }, ignoreResults)
    type.cast(SetMonoid(elements))
  }
  MultisetMonoid::class.java -> {
    val counts = LinkedHashMap<Any?, Int>()
    val _ = fold(nt.collect {
      (it as MultisetMonoid<*>).counts.forEach { (key, count) ->
        counts[key] = Math.addExact(counts[key] ?: 0, count)
      }
    }, ignoreResults)
    type.cast(MultisetMonoid(counts))
  }
  else -> null
}

private fun <F, M> NaturalTransformation<F, K1<Const.T, M>>.collect(append: (M) -> Unit) =
  object : NaturalTransformation<F, K1<Const.T, Unit>> {
    override fun <A> invoke(fa: K1<F, A>): Const<Unit, A> {
      append(Const.narrow(this@collect(fa)).value)
      return Const(Unit)
    }
  }
