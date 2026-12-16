package com.github.kotlinz.kotlinz.data.either

import com.github.kotlinz.kotlinz.law.BifunctorLaw
import com.github.kotlinz.kotlinz.law.MonadLaw
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class EitherTest : DescribeSpec({
    describe("Either") {
        context("as Monad") {
            val law = MonadLaw(object : EitherMonad<Int> {})

            context("with Int.MAX_VALUE") {
                it("should satisfy laws") { law.assertSatisfyingMonadLaw(Int.MAX_VALUE) }
            }

            context("with Int.MIN_VALUE") {
                it("should satisfy laws") { law.assertSatisfyingMonadLaw(Int.MIN_VALUE) }
            }

            context("with String") {
                it("should satisfy laws") { law.assertSatisfyingMonadLaw("Monad Law") }
            }
        }

        context("pure and join") {
            it("should wrap a value in Right and flatten nested successes") {
                val success = Either.pure<String, Int>(42)

                success shouldBe Either.Right<String, Int>(42)
                Either.join<String, Int>(Either.Right(success)) shouldBe success
            }

            it("should preserve errors from either layer") {
                val inner = Either.Left<String, Int>("inner")

                Either.join<String, Int>(Either.Right(inner)) shouldBe inner
                Either.join<String, Int>(Either.Left("outer")) shouldBe Either.Left<String, Int>("outer")
            }
        }

        context("monadic lifting") {
            val first = Either.pure<String, Int>(1)
            val second = Either.pure<String, Int>(2)
            val third = Either.pure<String, Int>(3)

            it("should apply lifted functions to Right values in argument order") {
                Either.liftM<String, Int, String> { "value=$it" }(first) shouldBe Either.Right<String, String>("value=1")
                Either.liftM2<String, Int, Int, Int> { a, b -> a - b }(first, second) shouldBe Either.Right<String, Int>(-1)
                Either.liftM3<String, Int, Int, Int, String> { a, b, c -> "$a$b$c" }(first, second, third) shouldBe
                    Either.Right<String, String>("123")
            }

            it("should return the first Left without applying the lifted function") {
                val invalid = Either.Left<String, Int>("invalid value")
                val missing = Either.Left<String, Int>("missing value")
                val liftOne = Either.liftM<String, Int, Int> { error("unexpected application") }
                val liftTwo = Either.liftM2<String, Int, Int, Int> { _, _ -> error("unexpected application") }
                val liftThree = Either.liftM3<String, Int, Int, Int, Int> { _, _, _ -> error("unexpected application") }

                liftOne(invalid) shouldBe invalid
                liftTwo(invalid, missing) shouldBe invalid
                liftTwo(first, missing) shouldBe missing
                liftThree(invalid, missing, third) shouldBe invalid
                liftThree(first, invalid, missing) shouldBe invalid
                liftThree(first, second, missing) shouldBe missing
            }
        }

        context("bind") {
            it("should return the continuation's result after a Right") {
                val input = Either.Right<String, Int>(21)

                (input bind { Either.Right<String, Int>(it * 2) }) shouldBe Either.Right<String, Int>(42)
                (input bind { Either.Left<String, Int>("invalid value: $it") }) shouldBe
                    Either.Left<String, Int>("invalid value: 21")
            }

            it("should preserve a Left without invoking the continuation") {
                val input = Either.Left<String, Int>("invalid input")

                input.bind<Int> { error("unexpected continuation") } shouldBe input
            }
        }

        context("ap") {
            it("should apply a Right function to a Right value") {
                val double = Either.Right<String, (Int) -> Int> { it * 2 }

                (Either.Right<String, Int>(21) ap double) shouldBe Either.Right<String, Int>(42)
            }

            it("should preserve a Left value without applying the function") {
                val input = Either.Left<String, Int>("invalid input")
                val function = Either.Right<String, (Int) -> Int> { error("unexpected application") }

                (input ap function) shouldBe input
            }

            it("should return the function's error when both sides are Left") {
                val input = Either.Left<String, Int>("invalid input")
                val function = Either.Left<String, (Int) -> Int>("missing function")

                (input ap function) shouldBe Either.Left<String, Int>("missing function")
            }
        }

        context("applicative lifting") {
            val first = Either.Right<String, Int>(1)
            val second = Either.Right<String, Int>(2)
            val third = Either.Right<String, Int>(3)

            it("should apply lifted functions to Right values in argument order") {
                Either.liftA<String, Int, String> { "value=$it" }(first) shouldBe Either.Right<String, String>("value=1")
                Either.liftA2<String, Int, Int, Int> { a, b -> a - b }(first, second) shouldBe Either.Right<String, Int>(-1)
                Either.liftA3<String, Int, Int, Int, String> { a, b, c -> "$a$b$c" }(first, second, third) shouldBe
                    Either.Right<String, String>("123")
            }

            it("should return the first Left without applying the lifted function") {
                val invalid = Either.Left<String, Int>("invalid value")
                val missing = Either.Left<String, Int>("missing value")
                val liftOne = Either.liftA<String, Int, Int> { error("unexpected application") }
                val liftTwo = Either.liftA2<String, Int, Int, Int> { _, _ -> error("unexpected application") }
                val liftThree = Either.liftA3<String, Int, Int, Int, Int> { _, _, _ -> error("unexpected application") }

                liftOne(invalid) shouldBe invalid
                liftTwo(invalid, missing) shouldBe invalid
                liftThree(first, invalid, missing) shouldBe invalid
                liftThree(first, second, missing) shouldBe missing
            }
        }

        context("as Bifunctor") {
            val law = BifunctorLaw(object : EitherBifunctor {})
            val f = { s: String -> s + "!" }
            val g = { s: String -> s.uppercase() }
            val h = { i: Int -> i + 1 }
            val i = { i: Int -> i * 2 }

            it("should satisfy laws with Left") { law.assertSatisfyingBifunctorLaw(Either.Left<String, Int>("left"), f, g, h, i) }
            it("should satisfy laws with Right") { law.assertSatisfyingBifunctorLaw(Either.Right<String, Int>(1), f, g, h, i) }

            it("should map the left side only with first") {
                (Either.Left<String, Int>("a") first g) shouldBe Either.Left<String, Int>("A")
                (Either.Right<String, Int>(1) first g) shouldBe Either.Right<String, Int>(1)
            }

            it("should map the right side only with second") {
                (Either.Right<String, Int>(1) second h) shouldBe Either.Right<String, Int>(2)
                (Either.Left<String, Int>("a") second h) shouldBe Either.Left<String, Int>("a")
            }
        }
    }
})
