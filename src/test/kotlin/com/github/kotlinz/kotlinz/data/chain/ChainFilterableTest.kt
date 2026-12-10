package com.github.kotlinz.kotlinz.data.chain

import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.listk.ListKApplicative
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeApplicative
import com.github.kotlinz.kotlinz.law.FilterableLaw
import com.github.kotlinz.kotlinz.law.WitherableLaw
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ChainFilterableTest : DescribeSpec({
    describe("Chain") {
        val even = { x: Int -> if (x % 2 == 0) Maybe.Just(x / 2) else Maybe.None<Int>() }
        val positive = { x: Int -> if (x > 0) Maybe.Just(x - 1) else Maybe.None<Int>() }
        val xs = chainOf(0, 1) + chainOf(2, 3) append 4

        context("as Filterable") {
            val law = FilterableLaw(object : ChainFilterable {})

            it("should satisfy laws") {
                law.assertSatisfyingFilterableLaw(xs, even, positive, { x -> x > 1 }, { x -> x + 1 })
                law.assertSatisfyingFilterableLaw(Chain.empty(), even, positive, { x -> x > 1 }, { x -> x + 1 })
            }
            it("should filter, mapFilter and collect preserving order") {
                (xs filter { it % 2 == 1 }) shouldBe chainOf(1, 3)
                (xs mapFilter even) shouldBe chainOf(0, 1, 2)
                (xs collect { if (it > 2) "n$it" else null }) shouldBe chainOf("n3", "n4")
            }
            it("should map each element once and retain Just values, including null, in order") {
                val visited = mutableListOf<Int>()
                val result = xs.mapFilter<String?> { value ->
                    visited.add(value)
                    when (value) {
                        0, 4 -> Maybe.Just("n$value")
                        2 -> Maybe.Just(null)
                        else -> Maybe.None()
                    }
                }

                visited shouldBe listOf(0, 1, 2, 3, 4)
                result.toList() shouldBe listOf("n0", null, "n4")
            }
            it("should apply each callback before reading the next element even when all results are dropped") {
                val events = mutableListOf<String>()
                val input = object : AbstractList<Int>() {
                    override val size: Int = 2
                    override fun get(index: Int): Int {
                        events.add("read $index")
                        return index
                    }
                }.toChain() append 2
                val expected = listOf("read 0", "visit 0", "read 1", "visit 1", "visit 2")

                input.filter {
                    events.add("visit $it")
                    false
                } shouldBe Chain.empty<Int>()
                events shouldBe expected
                events.clear()
                input.collect<String> {
                    events.add("visit $it")
                    null
                } shouldBe Chain.empty<String>()
                events shouldBe expected
            }
        }

        context("as Witherable") {
            val law = WitherableLaw(object : ChainWitherable {})
            val maybe = object : MaybeApplicative {}

            it("should satisfy laws") { law.assertSatisfyingWitherableLaw(xs, even) { x -> x > 1 } }
            it("should filter each applicative result independently") {
                val listK = object : ListKApplicative {}
                val result = chainOf(1, 2).wither(listK) { value ->
                    listKOf(Maybe.Just(value), Maybe.None<Int>())
                }

                ListK.narrow(result).value shouldBe listOf(chainOf(1, 2), chainOf(1), chainOf(2), Chain.empty())
            }
            it("should wither and filterA with an effect") {
                xs.wither(maybe) { Maybe.Just(even(it)) } shouldBe Maybe.Just(chainOf(0, 1, 2))
                xs.filterA(maybe) { Maybe.Just(it > 2) } shouldBe Maybe.Just(chainOf(3, 4))
            }
        }
    }
})
