package com.github.kotlinz.kotlinz.data.nonemptylist

import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.data.io.IOMonad
import com.github.kotlinz.kotlinz.data.listk.ListKApplicative
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeApplicative
import com.github.kotlinz.kotlinz.law.TraversableLaw
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class NonEmptyListTraversableTest : DescribeSpec({
    describe("NonEmptyList") {
        context("as Traversable") {
            val law = TraversableLaw(object : NonEmptyListTraversable {})
            val maybe = object : MaybeApplicative {}
            val positive = { x: Int -> if (x > 0) Maybe.Just(x) else Maybe.None<Int>() }
            val g = { x: Int -> listKOf(x, x * 2) }

            it("should satisfy laws with multiple elements") { law.assertSatisfyingTraversableLaw(nonEmptyListOf(1, 2, 3), positive, g) }
            it("should satisfy laws with failing element") { law.assertSatisfyingTraversableLaw(nonEmptyListOf(1, -2), positive, g) }
            it("should satisfy laws with single element") { law.assertSatisfyingTraversableLaw(nonEmptyListOf(1), positive, g) }

            it("should traverse when every element succeeds") {
                nonEmptyListOf(1, 2, 3).traverse(maybe, positive) shouldBe Maybe.Just(nonEmptyListOf(1, 2, 3))
            }

            it("should short-circuit when an element fails") {
                nonEmptyListOf(-1, 2).traverse(maybe, positive) shouldBe Maybe.None<NonEmptyList<Int>>()
                nonEmptyListOf(1, -2).traverse(maybe, positive) shouldBe Maybe.None<NonEmptyList<Int>>()
            }

            it("should invoke callbacks right to left and run effects left to right") {
                val callbacks = mutableListOf<Int>()
                val effects = mutableListOf<Int>()
                val result = nonEmptyListOf(1, 2, 3).traverse(object : IOMonad {}) { value ->
                    callbacks.add(value)
                    IO {
                        effects.add(value)
                        value * 10
                    }
                }

                callbacks shouldBe listOf(3, 2, 1)
                effects shouldBe emptyList<Int>()
                IO.narrow(result).unsafeRun() shouldBe nonEmptyListOf(10, 20, 30)
                effects shouldBe listOf(1, 2, 3)
            }

            it("should keep every branching result independent") {
                val result = nonEmptyListOf(1, 2, 3).traverse(object : ListKApplicative {}) { value ->
                    if (value == 3) listKOf(value) else listKOf(value, -value)
                }
                result shouldBe listKOf(
                    nonEmptyListOf(1, 2, 3), nonEmptyListOf(1, -2, 3),
                    nonEmptyListOf(-1, 2, 3), nonEmptyListOf(-1, -2, 3),
                )
            }

            it("should sequence a list of Maybe") {
                NonEmptyList.sequence(maybe, nonEmptyListOf(Maybe.Just(1), Maybe.Just(2))) shouldBe Maybe.Just(nonEmptyListOf(1, 2))
            }
        }

        context("as Traversable1") {
            it("should invoke callbacks right to left and run effects left to right") {
                val callbacks = mutableListOf<Int>()
                val effects = mutableListOf<Int>()
                val result = nonEmptyListOf(1, 2, 3).traverse1(object : IOMonad {}) { value ->
                    callbacks.add(value)
                    IO {
                        effects.add(value)
                        value * 10
                    }
                }

                callbacks shouldBe listOf(3, 2, 1)
                effects shouldBe emptyList<Int>()
                IO.narrow(result).unsafeRun() shouldBe nonEmptyListOf(10, 20, 30)
                effects shouldBe listOf(1, 2, 3)
            }

            it("should keep every branching result independent") {
                val result = nonEmptyListOf(1, 2, 3).traverse1(object : ListKApplicative {}) { value ->
                    if (value == 3) listKOf(value) else listKOf(value, -value)
                }
                result shouldBe listKOf(
                    nonEmptyListOf(1, 2, 3), nonEmptyListOf(1, -2, 3),
                    nonEmptyListOf(-1, 2, 3), nonEmptyListOf(-1, -2, 3),
                )
            }
        }
    }
})
