package com.github.kotlinz.kotlinz.data.nonemptylist

import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoid.toStringMonoid
import com.github.kotlinz.kotlinz.law.FoldableLaw
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import java.util.LinkedList

class NonEmptyListFoldableTest : DescribeSpec({
    describe("NonEmptyList") {
        context("as Foldable") {
            val foldable = object : NonEmptyListFoldable {}
            val law = FoldableLaw(foldable)

            it("should satisfy laws with multiple elements") { law.assertSatisfyingFoldableLaw(nonEmptyListOf(1, 2, 3)) }
            it("should satisfy laws with single element") { law.assertSatisfyingFoldableLaw(nonEmptyListOf(1)) }

            it("should fold from the left") {
                nonEmptyListOf(1, 2, 3).foldl(10) { acc, a -> acc - a } shouldBe 4
            }

            it("should fold from the right") {
                nonEmptyListOf(1, 2, 3).foldr(10) { a, acc -> a - acc } shouldBe -8
            }

            it("should invoke reducers in fold order with a linked-list tail") {
                val tail = object : LinkedList<Int>(listOf(2, 3, 4)) {
                    override fun get(index: Int): Int = error("Unexpected indexed access at $index")
                }
                val list = NonEmptyList(1, tail)
                val visits = mutableListOf<Int>()

                list.foldl(0) { acc, a ->
                    visits.add(a)
                    acc + a
                } shouldBe 10
                visits shouldBe listOf(1, 2, 3, 4)

                visits.clear()
                list.foldr(0) { a, acc ->
                    visits.add(a)
                    a + acc
                } shouldBe 10
                visits shouldBe listOf(4, 3, 2, 1)
            }

            it("should apply each reducer once to the head of a singleton") {
                val list = nonEmptyListOf(3)
                list.foldl("seed") { acc, a -> "($acc, $a)" } shouldBe "(seed, 3)"
                list.foldr("seed") { a, acc -> "($a, $acc)" } shouldBe "(3, seed)"
            }

            it("should foldMap in order") {
                nonEmptyListOf(1, 2, 3).foldMap(StringMonoid::class.java) { it.toString().toStringMonoid() } shouldBe "123".toStringMonoid()
            }

            it("should never be empty") {
                foldable.isEmpty(nonEmptyListOf(1)) shouldBe false
                foldable.length(nonEmptyListOf(1, 2)) shouldBe 2
            }
        }
    }
})
