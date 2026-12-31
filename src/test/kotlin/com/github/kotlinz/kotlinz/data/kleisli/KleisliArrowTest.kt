package com.github.kotlinz.kotlinz.data.kleisli

import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeMonad
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class KleisliArrowTest : DescribeSpec({
    val monad = object : MaybeMonad {}
    val parse = Kleisli(monad) { input: String ->
        input.toIntOrNull()?.let { Maybe.Just(it) } ?: Maybe.None<Int>()
    }
    val increment = Kleisli.arr(monad) { n: Int -> n + 1 }

    describe("Kleisli arrows") {
        it("should lift the input unchanged with id") {
            Kleisli.id<Maybe.T, String>(monad).run("42") shouldBe Maybe.Just("42")
        }

        it("should feed a successful result into the next arrow from left to right") {
            parse.compose(increment).run("41") shouldBe Maybe.Just(42)
        }

        it("should skip the next arrow when parsing fails") {
            val unexpected = Kleisli.arr<Maybe.T, Int, Int>(monad) { error("Unexpected call") }

            parse.compose(unexpected).run("invalid") shouldBe Maybe.None<Int>()
        }

        it("should swap the components of a pair") {
            val swap = Kleisli.swap<Maybe.T, String, Int>(monad)

            Kleisli.narrow(swap).run("a" to 2) shouldBe Maybe.Just(2 to "a")
        }

        it("should preserve the first component when mapping the second") {
            Kleisli.narrow(parse.second<String>()).run("a" to "2") shouldBe Maybe.Just("a" to 2)
        }

        it("should split a pair between the arrows and propagate failure") {
            val split = Kleisli.narrow(increment.split(parse))

            split.run(1 to "3") shouldBe Maybe.Just(2 to 3)
            split.run(1 to "invalid") shouldBe Maybe.None<Pair<Int, Int>>()
        }

        it("should combine results from the same input in arrow order") {
            val length = Kleisli.arr(monad) { input: String -> input.length }

            Kleisli.narrow(parse.combine(length)).run("42") shouldBe Maybe.Just(42 to 2)
        }
    }
})
