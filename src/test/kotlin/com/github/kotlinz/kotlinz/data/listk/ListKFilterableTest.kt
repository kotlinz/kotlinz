package com.github.kotlinz.kotlinz.data.listk

import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeApplicative
import com.github.kotlinz.kotlinz.law.FilterableLaw
import com.github.kotlinz.kotlinz.law.WitherableLaw
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ListKFilterableTest : DescribeSpec({
    describe("ListK") {
        val even = { x: Int -> if (x % 2 == 0) Maybe.Just(x / 2) else Maybe.None<Int>() }
        val positive = { x: Int -> if (x > 0) Maybe.Just(x - 1) else Maybe.None<Int>() }
        val xs = listKOf(0, 1, 2, 3, 4)

        context("as Filterable") {
            val law = FilterableLaw(object : ListKFilterable {})

            it("should satisfy laws") {
                law.assertSatisfyingFilterableLaw(xs, even, positive, { x -> x > 1 }, { x -> x + 1 })
                law.assertSatisfyingFilterableLaw(listKOf(), even, positive, { x -> x > 1 }, { x -> x + 1 })
            }

            it("should filter, mapFilter and collect preserving order") {
                (xs filter { it % 2 == 1 }) shouldBe listKOf(1, 3)
                (xs mapFilter even) shouldBe listKOf(0, 1, 2)
                (xs collect { if (it > 2) "n$it" else null }) shouldBe listKOf("n3", "n4")
            }

            it("should invoke the mapFilter callback once per input and keep results in encounter order") {
                val visited = mutableListOf<Int>()
                val result = listKOf(4, 1, 2, 3, 4).mapFilter { x ->
                    visited.add(x)
                    even(x)
                }

                visited shouldBe listOf(4, 1, 2, 3, 4)
                result shouldBe listKOf(2, 1, 2)
                shouldThrow<UnsupportedOperationException> { (result.value as MutableList<Int>).clear() }
            }

            it("should return an empty list for empty or fully rejected inputs") {
                listKOf<Int>().mapFilter(even) shouldBe listKOf<Int>()
                listKOf(1, 3).mapFilter(even) shouldBe listKOf<Int>()
            }

            it("should preserve Just(null) in mapFilter and catMaybes") {
                val values = listKOf<Maybe<Int?>>(Maybe.Just(1), Maybe.None(), Maybe.Just(null), Maybe.Just(2))
                val expected = listKOf(1, null, 2)

                values.mapFilter { it } shouldBe expected
                ListK.catMaybes(values) shouldBe expected
            }

            it("should drop None elements with catMaybes") {
                ListK.catMaybes(listKOf(Maybe.Just(1), Maybe.None(), Maybe.Just(3))) shouldBe listKOf(1, 3)
            }
        }

        context("as Witherable") {
            val law = WitherableLaw(object : ListKWitherable {})
            val maybe = object : MaybeApplicative {}

            it("should satisfy laws") { law.assertSatisfyingWitherableLaw(xs, even) { x -> x > 1 } }

            it("should wither with an effect") {
                val halveNonNegative = { x: Int -> if (x < 0) Maybe.None<Maybe<Int>>() else Maybe.Just(even(x)) }
                xs.wither(maybe, halveNonNegative) shouldBe Maybe.Just(listKOf(0, 1, 2))
                listKOf(2, -1).wither(maybe, halveNonNegative) shouldBe Maybe.None()
            }

            it("should filterA with an effect") {
                xs.filterA(maybe) { Maybe.Just(it > 2) } shouldBe Maybe.Just(listKOf(3, 4))
                xs.filterA(maybe) { if (it == 3) Maybe.None() else Maybe.Just(true) } shouldBe Maybe.None()
            }
        }
    }
})
