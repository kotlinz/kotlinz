package com.github.kotlinz.kotlinz.data.const

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.data.freeap.FreeAp
import com.github.kotlinz.kotlinz.data.freeselective.FreeSelective
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.type.transformation.NaturalTransformation
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class CollectConcatenationTest : DescribeSpec({
    describe("static concatenation") {
        val size = 100_000

        it("collects a skewed FreeAp in function-first order without applying maps") {
            val program = (1 until size).fold(FreeAp.lift(Key<Unit>(0))) { prefix, index ->
                FreeAp.lift(Key<Unit>(index)) ap prefix.fmap<(Unit) -> Unit> { error("Unexpected map") }
            }
            val lists = Keys { ListMonoid(listOf(it)) }
            val strings = Keys { StringMonoid("$it;") }

            program.analyze(ListMonoid::class.java, lists).value shouldBe (0 until size).toList()
            program.analyze(StringMonoid::class.java, strings).value shouldBe (0 until size).joinToString("") { "$it;" }
            lists.calls shouldBe size
            strings.calls shouldBe size
        }

        it("collects a deep FreeSelective without evaluating conditions or combiners") {
            val program = (1 until size).fold(FreeSelective.lift(Key<Unit>(0))) { prefix, index ->
                val condition = prefix.fmap<Either<Unit, Unit>> { error("Unexpected map") }
                FreeSelective.Select(condition, Key<Unit>(index)) { _, _ -> error("Unexpected combine") }
            }
            val lists = Keys { ListMonoid(listOf(it)) }
            val strings = Keys { StringMonoid("$it;") }

            program.analyze(ListMonoid::class.java, lists).value shouldBe (0 until size).toList()
            program.analyze(StringMonoid::class.java, strings).value shouldBe (0 until size).joinToString("") { "$it;" }
            lists.calls shouldBe size
            strings.calls shouldBe size
        }

        it("includes each occurrence of a shared instruction in both possible branches") {
            val shared = FreeSelective.lift(Key<Unit>(1))
            val condition = FreeSelective.lift(Key<Boolean>(0))
            val program = FreeSelective.narrow(FreeSelective.selective<Key.T>().ifS(condition, shared, shared))
            val lists = Keys { ListMonoid(listOf(it, null)) }

            program.analyze(ListMonoid::class.java, lists).value shouldBe listOf(0, null, 1, null, 1, null)
            lists.calls shouldBe 3
        }

        it("returns the identities for empty programs without translating anything") {
            val ap = FreeAp.pure<Key.T, Unit>(Unit)
            val selective = FreeSelective.pure<Key.T, Unit>(Unit)
            val lists = Keys<ListMonoid> { error("Unexpected instruction") }
            val strings = Keys<StringMonoid> { error("Unexpected instruction") }

            ap.analyze(ListMonoid::class.java, lists) shouldBe ListMonoid()
            ap.analyze(StringMonoid::class.java, strings) shouldBe StringMonoid()
            selective.analyze(ListMonoid::class.java, lists) shouldBe ListMonoid()
            selective.analyze(StringMonoid::class.java, strings) shouldBe StringMonoid()
        }
    }
})

private class Key<A>(val index: Int): K1<Key.T, A> {
    class T
}

private class Keys<M>(val summary: (Int) -> M): NaturalTransformation<Key.T, K1<Const.T, M>> {
    var calls = 0

    override fun <A> invoke(fa: K1<Key.T, A>): Const<M, A> {
        calls++
        return Const(summary((fa as Key<A>).index))
    }
}
