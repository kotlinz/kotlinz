package com.github.kotlinz.kotlinz.data.listk

import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.data.either.EitherMonad
import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.data.io.IOMonad
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeApplicative
import com.github.kotlinz.kotlinz.law.TraversableLaw
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ListKTraversableTest : DescribeSpec({
    describe("ListK") {
        context("as Traversable") {
            val law = TraversableLaw(object : ListKTraversable {})
            val maybe = object : MaybeApplicative {}
            val positive = { x: Int -> if (x > 0) Maybe.Just(x) else Maybe.None<Int>() }
            val g = { x: Int -> listKOf(x, x * 2) }

            it("should satisfy laws with non-empty list") { law.assertSatisfyingTraversableLaw(listKOf(1, 2, 3), positive, g) }
            it("should satisfy laws with failing element") { law.assertSatisfyingTraversableLaw(listKOf(1, -2, 3), positive, g) }
            it("should satisfy laws with empty list") { law.assertSatisfyingTraversableLaw(listKOf<Int>(), positive, g) }

            it("should return one empty result without invoking the callback") {
                val result = ListK.empty<Int>().traverse<ListK.T, Int>(object : ListKApplicative {}) { error("Unexpected callback") }
                result shouldBe listKOf(ListK.empty<Int>())
            }

            it("should keep branches independent and in input order") {
                val result = listKOf(1, 2).traverse(object : ListKApplicative {}) { listKOf(it, -it) }
                result shouldBe listKOf(listKOf(1, 2), listKOf(1, -2), listKOf(-1, 2), listKOf(-1, -2))
            }

            it("should traverse when every element succeeds") {
                listKOf(1, 2, 3).traverse(maybe, positive) shouldBe Maybe.Just(listKOf(1, 2, 3))
            }

            it("should invoke every callback in reverse order when returning None") {
                val seen = mutableListOf<Int>()
                val result = listKOf(1, -2, 3).traverse(maybe) { value ->
                    seen.add(value)
                    positive(value)
                }

                seen shouldBe listOf(3, -2, 1)
                result shouldBe Maybe.None<ListK<Int>>()
            }

            it("should invoke every callback in reverse order and return the first Left in input order") {
                val seen = mutableListOf<Int>()
                val result = listKOf(1, -2, -3).traverse(object : EitherMonad<Int> {}) { value ->
                    seen.add(value)
                    if (value > 0) Either.Right<Int, Int>(value) else Either.Left(value)
                }

                seen shouldBe listOf(-3, -2, 1)
                result shouldBe Either.Left<Int, ListK<Int>>(-2)
            }

            it("should invoke callbacks right to left and run effects left to right") {
                val callbacks = mutableListOf<Int>()
                val effects = mutableListOf<Int>()
                val result = listKOf(1, 2, 3).traverse(object : IOMonad {}) { value ->
                    callbacks.add(value)
                    IO {
                        effects.add(value)
                        value * 10
                    }
                }

                callbacks shouldBe listOf(3, 2, 1)
                effects shouldBe emptyList<Int>()
                IO.narrow(result).unsafeRun() shouldBe listKOf(10, 20, 30)
                effects shouldBe listOf(1, 2, 3)
            }

            it("should sequence a list of Maybe") {
                ListK.sequence(maybe, listKOf(Maybe.Just(1), Maybe.Just(2))) shouldBe Maybe.Just(listKOf(1, 2))
                ListK.sequence(maybe, listKOf(Maybe.Just(1), Maybe.None())) shouldBe Maybe.None<ListK<Int>>()
            }

            it("should sequence into every combination with ListK applicative") {
                val result = ListK.sequence(object : ListKApplicative {}, listKOf(listKOf(1, 2), listKOf(3, 4)))
                result shouldBe listKOf(listKOf(1, 3), listKOf(1, 4), listKOf(2, 3), listKOf(2, 4))
            }
        }
    }
})
