package com.github.kotlinz.kotlinz.data.listk

import com.github.kotlinz.kotlinz.data.monoid.MultisetMonoid
import com.github.kotlinz.kotlinz.data.monoid.SetMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ListKSetFoldMapTest : DescribeSpec({
    describe("foldMap with sets and multisets") {
        @Suppress("UNCHECKED_CAST")
        val setType = SetMonoid::class.java as Class<SetMonoid<Int>>
        @Suppress("UNCHECKED_CAST")
        val multisetType = MultisetMonoid::class.java as Class<MultisetMonoid<Int>>
        val sets = MonoidOf.from(setType)
        val multisets = MonoidOf.from(multisetType)

        it("returns the identities without mapping empty inputs") {
            val empty = listKOf<Int>()
            empty.foldMap(setType) { error("Unexpected mapping") } shouldBe SetMonoid<Int>()
            empty.foldMap(multisetType) { error("Unexpected mapping") } shouldBe MultisetMonoid<Int>()
            empty.foldMap(sets) { error("Unexpected mapping") } shouldBe SetMonoid<Int>()
            empty.foldMap(multisets) { error("Unexpected mapping") } shouldBe MultisetMonoid<Int>()
        }

        it("merges equal keys in first-seen order and returns unmodifiable snapshots") {
            val input = listKOf(300, 100, 300)
            val elements = input.foldMap(sets) { SetMonoid(setOf(it, 200)) }.value
            val counts = input.foldMap(multisetType) { MultisetMonoid(mapOf(it to 2, 200 to 1)) }.counts

            elements.toList() shouldBe listOf(300, 200, 100)
            counts.toList() shouldBe listOf(300 to 4, 200 to 3, 100 to 2)
            shouldThrow<UnsupportedOperationException> { (elements as MutableSet).clear() }
            shouldThrow<UnsupportedOperationException> { (counts as MutableMap).clear() }
        }

        it("throws on count overflow before mapping the next input") {
            shouldThrow<ArithmeticException> {
                listKOf(Int.MAX_VALUE, 1, 0).foldMap(multisets) {
                    check(it != 0)
                    MultisetMonoid(mapOf(1 to it))
                }
            }
        }

        it("combines 100,000 distinct singleton chunks through both overloads") {
            val input = ListK(List(100_000) { it })
            val singleton = { i: Int -> SetMonoid(setOf(i)) }
            val singleCount = { i: Int -> MultisetMonoid(mapOf(i to 1)) }

            input.foldMap(setType, singleton).value.size shouldBe 100_000
            input.foldMap(sets, singleton).value.size shouldBe 100_000
            input.foldMap(multisetType, singleCount).counts.size shouldBe 100_000
            input.foldMap(multisets, singleCount).counts.size shouldBe 100_000
        }

        it("respects custom dictionaries for both value types") {
            val input = listKOf(1, 2)
            val reverse = MonoidOf(SetMonoid<Int>()) { a, b -> SetMonoid(b.value union a.value) }
            val last = MonoidOf(MultisetMonoid<Int>()) { _, b -> b }

            input.foldMap(reverse) { SetMonoid(setOf(it)) }.value.toList() shouldBe listOf(2, 1)
            input.foldMap(last) { MultisetMonoid(mapOf(it to 1)) }.counts shouldBe mapOf(2 to 1)
        }
    }
})
