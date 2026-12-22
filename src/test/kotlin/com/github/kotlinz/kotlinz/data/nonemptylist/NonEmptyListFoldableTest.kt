package com.github.kotlinz.kotlinz.data.nonemptylist

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoid.toStringMonoid
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import com.github.kotlinz.kotlinz.law.FoldableLaw
import com.github.kotlinz.kotlinz.type.group.Semigroup
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import java.util.LinkedList

class NonEmptyListFoldableTest : DescribeSpec({
    describe("NonEmptyList") {
        context("as Foldable") {
            val foldable = object : NonEmptyListFoldable {}
            val law = FoldableLaw(foldable)
            val noFold = object : NonEmptyListFoldable {
                override fun <A, B> foldl(initial: B, f: (B, A) -> B, v: K1<NonEmptyList.T, A>): B =
                    error("Unexpected foldl")
            }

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
            }

            it("should include the head in the length") {
                foldable.length(nonEmptyListOf(1)) shouldBe 1
                foldable.length(nonEmptyListOf(1, 2)) shouldBe 2
            }

            it("should read every suffix head without folding, including a null head") {
                val heads = nonEmptyListOf(1, null, 3).extend { noFold.firstOrNone(it) }
                heads shouldBe nonEmptyListOf<Maybe<Int?>>(Maybe.Just(1), Maybe.Just(null), Maybe.Just(3))
            }

            it("should stop at a successful head without folding") {
                noFold.firstMap(nonEmptyListOf(1, 2)) {
                    if (it != 1) error("Unexpected tail element")
                    Maybe.Just(it)
                } shouldBe Maybe.Just(1)
            }

            it("should map in order until the first Just, even when it contains null") {
                val visits = mutableListOf<Int?>()
                val result = noFold.firstMap(nonEmptyListOf(1, 2, null, 4)) {
                    visits.add(it)
                    if (it == null) Maybe.Just<String?>(null) else Maybe.None()
                }

                result shouldBe Maybe.Just<String?>(null)
                visits shouldBe listOf(1, 2, null)
            }

            it("should visit all elements in order when none match") {
                val visits = mutableListOf<Int>()
                noFold.firstMap(nonEmptyListOf(1, 2, 3)) {
                    visits.add(it)
                    Maybe.None<Int>()
                } shouldBe Maybe.None<Int>()
                visits shouldBe listOf(1, 2, 3)
            }

            it("should read the length of each shared suffix without folding") {
                nonEmptyListOf(1, 2, 3, 4, 5).extend { noFold.length(it) } shouldBe nonEmptyListOf(5, 4, 3, 2, 1)
            }
        }

        context("as Foldable1") {
            val foldable = object : NonEmptyListFoldable1 {
                override fun <A> toList(v: K1<NonEmptyList.T, A>): List<A> = error("Unexpected toList")
            }

            it("should return the head of a singleton as its last element") {
                foldable.last(nonEmptyListOf(1)) shouldBe 1
            }

            it("should preserve a null last element") {
                foldable.last(nonEmptyListOf(1, 2, null)) shouldBe null
            }

            it("should read the last element of each shared suffix without materializing it") {
                nonEmptyListOf(1, 2, 3, 4, 5).extend { foldable.last(it) } shouldBe nonEmptyListOf(5, 5, 5, 5, 5)
            }

            it("should reduce mapped Int values using a maximum semigroup") {
                val maximum = SemigroupOf<Int>(::maxOf)

                nonEmptyListOf("2", "7", "3").reduceMap(maximum, String::toInt) shouldBe 7
            }

            it("should combine mapped values from left to right using a semigroup dictionary") {
                val combines = mutableListOf<Pair<String, String>>()
                val concatenate = SemigroupOf<String> { left, right ->
                    combines.add(left to right)
                    left + right
                }

                nonEmptyListOf(1, 2, 3).reduceMap(concatenate, Int::toString) shouldBe "123"
                combines shouldBe listOf("1" to "2", "12" to "3")
            }

            it("should return the mapped value of a singleton without calling the dictionary") {
                val semigroup = SemigroupOf<String> { _, _ -> error("Unexpected combine") }

                nonEmptyListOf(3).reduceMap(semigroup, Int::toString) shouldBe "3"
            }

            it("should map in order and construct one semigroup for all combines") {
                RecordingSemigroup.events.clear()
                val list = nonEmptyListOf(1, 2, 3, 4)

                val result = list.reduceMap(RecordingSemigroup::class.java, RecordingSemigroup.Companion::mapped)

                result.value shouldBe "1234"
                RecordingSemigroup.events shouldBe listOf(
                    "map 1", "map 2", "map 3", "map 4",
                    "construct", "combine 1 and 2", "combine 12 and 3", "combine 123 and 4",
                )
            }

            it("should map a singleton without constructing a semigroup receiver") {
                RecordingSemigroup.events.clear()
                val list = nonEmptyListOf(1)

                val result = list.reduceMap(RecordingSemigroup::class.java, RecordingSemigroup.Companion::mapped)

                result.value shouldBe "1"
                RecordingSemigroup.events shouldBe listOf("map 1")
            }
        }
    }
}) {
    class RecordingSemigroup(val value: String) : Semigroup<String, RecordingSemigroup> {
        constructor() : this("") {
            events.add("construct")
        }

        override fun op(a: RecordingSemigroup, b: RecordingSemigroup): RecordingSemigroup {
            events.add("combine ${a.value} and ${b.value}")
            return RecordingSemigroup(a.value + b.value)
        }

        companion object {
            val events = mutableListOf<String>()

            fun mapped(value: Int): RecordingSemigroup {
                events.add("map $value")
                return RecordingSemigroup(value.toString())
            }
        }
    }
}
