package com.github.kotlinz.kotlinz.type

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.compose.Compose
import com.github.kotlinz.kotlinz.data.coproduct.Coproduct
import com.github.kotlinz.kotlinz.data.lazylist.LazyList
import com.github.kotlinz.kotlinz.data.lazylist.LazyListFoldable
import com.github.kotlinz.kotlinz.data.lazylist.lazyListOf
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.product.Product
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class CompositeFoldableTest : DescribeSpec({
    val lazy = object : LazyListFoldable {}
    val empty = LazyList.empty<Int>()
    val last = LazyList.cons(2) { error("Unexpected inner tail evaluation") }

    describe("ProductFoldable") {
        val foldable = Product.foldable(lazy, lazy)

        it("stops in the first component even for a nullable match") {
            val product = Product(last, LazyList.defer<Int> { error("Unexpected second component") })
            foldable.firstOrNone(product) shouldBe Maybe.Just(2)
            foldable.firstMap(product) { Maybe.Just<String?>(null) } shouldBe Maybe.Just(null)
            foldable.isEmpty(product) shouldBe false
        }

        it("continues to the second component after an empty list or a failed search") {
            val product = Product(empty, last)
            foldable.firstOrNone(product) shouldBe Maybe.Just(2)
            foldable.isEmpty(product) shouldBe false
            assertSearchOrder(foldable, Product(LazyList.pure(1), last))
        }
    }

    describe("ComposeFoldable") {
        val foldable = Compose.foldable(lazy, lazy)
        fun composeWith(first: LazyList<Int>): Compose<LazyList.T, LazyList.T, Int> =
            Compose(LazyList.cons(first) { LazyList.cons(last) { error("Unexpected outer tail evaluation") } })

        it("skips empty lists and stops before either tail") {
            val composed = composeWith(empty)
            foldable.firstOrNone(composed) shouldBe Maybe.Just(2)
            foldable.isEmpty(composed) shouldBe false
            assertSearchOrder(foldable, composeWith(LazyList.pure(1)))
        }

        it("returns no result when all inner lists are empty") {
            val composed = Compose<LazyList.T, LazyList.T, Int>(lazyListOf(empty, empty))
            foldable.firstOrNone(composed) shouldBe Maybe.None<Int>()
            foldable.firstMap(composed) { Maybe.Just(it) } shouldBe Maybe.None<Int>()
            foldable.isEmpty(composed) shouldBe true
        }
    }

    describe("CoproductFoldable") {
        val foldable = Coproduct.foldable(lazy, lazy)

        it("stops in the selected branch on either side") {
            val values = LazyList.cons(1) { last }
            val left = Coproduct.left<LazyList.T, LazyList.T, Int>(values)
            val right = Coproduct.right<LazyList.T, LazyList.T, Int>(values)
            listOf(left, right).forEach { branch ->
                foldable.firstOrNone(branch) shouldBe Maybe.Just(1)
                foldable.isEmpty(branch) shouldBe false
                assertSearchOrder(foldable, branch)
            }
        }
    }
})

private fun <F> assertSearchOrder(foldable: Foldable<F>, value: K1<F, Int>) {
    val visited = mutableListOf<Int>()
    foldable.firstMap(value) {
        visited.add(it)
        if (it == 2) Maybe.Just(it.toString()) else Maybe.None()
    } shouldBe Maybe.Just("2")
    visited shouldBe listOf(1, 2)
}
