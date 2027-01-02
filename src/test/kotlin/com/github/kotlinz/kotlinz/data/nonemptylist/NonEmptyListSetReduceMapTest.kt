package com.github.kotlinz.kotlinz.data.nonemptylist

import com.github.kotlinz.kotlinz.data.monoid.MultisetMonoid
import com.github.kotlinz.kotlinz.data.monoid.SetMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class NonEmptyListSetReduceMapTest : DescribeSpec({
    describe("foldMap and reduceMap with sets and multisets") {
        @Suppress("UNCHECKED_CAST")
        val setType = SetMonoid::class.java as Class<SetMonoid<Int>>
        @Suppress("UNCHECKED_CAST")
        val multisetType = MultisetMonoid::class.java as Class<MultisetMonoid<Int>>
        val sets = SemigroupOf.from(setType)
        val multisets = SemigroupOf.from(multisetType)

        it("returns the mapped singleton itself through both overloads") {
            val input = nonEmptyListOf(1)
            val set = SetMonoid(setOf(1))
            val multiset = MultisetMonoid(mapOf(1 to 2))

            (input.reduceMap(setType) { set } === set) shouldBe true
            (input.reduceMap(sets) { set } === set) shouldBe true
            (input.reduceMap(multisetType) { multiset } === multiset) shouldBe true
            (input.reduceMap(multisets) { multiset } === multiset) shouldBe true
        }

        it("merges structurally equal keys in first-seen order and returns unmodifiable snapshots") {
            val input = nonEmptyListOf(300, 100, 300)
            val set = { i: Int -> SetMonoid(setOf(i, 200)) }
            val multiset = { i: Int -> MultisetMonoid(mapOf(i to 2, 200 to 1)) }

            listOf(
                input.foldMap(setType, set),
                input.foldMap(MonoidOf.from(setType), set),
                input.reduceMap(setType, set),
                input.reduceMap(sets, set)
            ).forEach {
                it.value.toList() shouldBe listOf(300, 200, 100)
                shouldThrow<UnsupportedOperationException> { (it.value as MutableSet).clear() }
            }
            listOf(
                input.foldMap(multisetType, multiset),
                input.foldMap(MonoidOf.from(multisetType), multiset),
                input.reduceMap(multisetType, multiset),
                input.reduceMap(multisets, multiset)
            ).forEach {
                it.counts.toList() shouldBe listOf(300 to 4, 200 to 3, 100 to 2)
                shouldThrow<UnsupportedOperationException> { (it.counts as MutableMap).clear() }
            }
        }

        it("rejects overflow in foldMap and reduceMap with classes and dictionaries") {
            val input = nonEmptyListOf(Int.MAX_VALUE - 1, 1, 1)
            val multiset = { n: Int -> MultisetMonoid(mapOf(1 to n)) }

            shouldThrow<ArithmeticException> { input.foldMap(multisetType, multiset) }
            shouldThrow<ArithmeticException> { input.foldMap(MonoidOf.from(multisetType), multiset) }
            shouldThrow<ArithmeticException> { input.reduceMap(multisetType, multiset) }
            shouldThrow<ArithmeticException> { input.reduceMap(multisets, multiset) }
        }

        it("hashes distinct singleton keys a linear number of times through both overloads") {
            var hashes = 0
            class Key(val id: Int) {
                override fun hashCode(): Int {
                    hashes++
                    return id
                }
            }

            @Suppress("UNCHECKED_CAST")
            val setClass = SetMonoid::class.java as Class<SetMonoid<Key>>
            @Suppress("UNCHECKED_CAST")
            val multisetClass = MultisetMonoid::class.java as Class<MultisetMonoid<Key>>
            val size = 512
            val input = NonEmptyList(0, (1 until size).toList())
            val set = { i: Int -> SetMonoid(setOf(Key(i))) }
            val multiset = { i: Int -> MultisetMonoid(mapOf(Key(i) to 1)) }

            input.reduceMap(setClass, set).value.size shouldBe size
            input.reduceMap(SemigroupOf.from(setClass), set).value.size shouldBe size
            input.reduceMap(multisetClass, multiset).counts.size shouldBe size
            input.reduceMap(SemigroupOf.from(multisetClass), multiset).counts.size shouldBe size
            (hashes < 40 * size) shouldBe true
        }

        it("maps all inputs before combining left to right with custom dictionaries") {
            val events = mutableListOf<String>()
            val reverse = SemigroupOf<SetMonoid<Int>> { a, b ->
                events.add("combine ${a.value} and ${b.value}")
                SetMonoid(b.value union a.value)
            }
            val input = nonEmptyListOf(1, 2, 3)
            input.reduceMap(reverse) {
                events.add("map $it")
                SetMonoid(setOf(it))
            }.value.toList() shouldBe listOf(3, 2, 1)
            events shouldBe listOf("map 1", "map 2", "map 3", "combine [1] and [2]", "combine [2, 1] and [3]")

            val last = SemigroupOf<MultisetMonoid<Int>> { _, b -> b }
            input.reduceMap(last) { MultisetMonoid(mapOf(it to 1)) }.counts shouldBe mapOf(3 to 1)
        }
    }
})
