package com.github.kotlinz.kotlinz.data.lazylist

import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeApplicative
import com.github.kotlinz.kotlinz.law.FilterableLaw
import com.github.kotlinz.kotlinz.law.WitherableLaw
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class LazyListFilterableTest : DescribeSpec({
    describe("LazyList") {
        val even = { x: Int -> if (x % 2 == 0) Maybe.Just(x / 2) else Maybe.None<Int>() }
        val positive = { x: Int -> if (x > 0) Maybe.Just(x - 1) else Maybe.None<Int>() }
        val xs = lazyListOf(0, 1, 2, 3, 4)

        context("as Filterable") {
            val law = FilterableLaw(object : LazyListFilterable {})

            it("should satisfy laws") {
                law.assertSatisfyingFilterableLaw(xs, even, positive, { x -> x > 1 }, { x -> x + 1 })
                law.assertSatisfyingFilterableLaw(LazyList.empty(), even, positive, { x -> x > 1 }, { x -> x + 1 })
            }
            it("should filter, mapFilter and collect") {
                (xs filter { it % 2 == 1 }) shouldBe lazyListOf(1, 3)
                (xs mapFilter even) shouldBe lazyListOf(0, 1, 2)
                (xs collect { if (it > 2) "n$it" else null }) shouldBe lazyListOf("n3", "n4")
            }
            it("should skip a long rejected prefix without overflowing the stack") {
                val source = LazyList.fromList((1..100_000).toList())
                source.filter { it == 100_000 }.head() shouldBe Maybe.Just(100_000)
            }
            it("should evaluate only through each requested match and reuse previous results") {
                var advances = 0
                val source = LazyList.iterate(1) {
                    advances++
                    it + 1
                }
                val visited = mutableListOf<Int>()
                val result = source.mapFilter {
                    visited.add(it)
                    even(it)
                }

                visited shouldBe emptyList<Int>()
                repeat(2) { result.head() shouldBe Maybe.Just(1) }
                advances shouldBe 1
                visited shouldBe listOf(1, 2)
                repeat(2) { result.take(2).toList() shouldBe listOf(1, 2) }
                advances shouldBe 3
                visited shouldBe listOf(1, 2, 3, 4)
            }
            it("should preserve nullable Just values and skip None in catMaybes") {
                val filterable = object : LazyListFilterable {}
                val values = lazyListOf<Maybe<Int?>>(Maybe.None(), Maybe.Just(null), Maybe.Just(2), Maybe.None())
                filterable.catMaybes(values).toList() shouldBe listOf(null, 2)
            }
            it("should filter infinite lists lazily") {
                (LazyList.iterate(0) { it + 1 } filter { it % 1000 == 999 }).take(3).toList() shouldBe listOf(999, 1999, 2999)
            }
        }

        context("as Witherable") {
            val law = WitherableLaw(object : LazyListWitherable {})
            val maybe = object : MaybeApplicative {}

            it("should satisfy laws") { law.assertSatisfyingWitherableLaw(xs, even) { x -> x > 1 } }
            it("should wither and filterA with an effect") {
                xs.wither(maybe) { Maybe.Just(even(it)) } shouldBe Maybe.Just(lazyListOf(0, 1, 2))
                xs.filterA(maybe) { Maybe.Just(it > 2) } shouldBe Maybe.Just(lazyListOf(3, 4))
                xs.filterA(maybe) { if (it == 3) Maybe.None() else Maybe.Just(true) } shouldBe Maybe.None()
            }
        }
    }
})
