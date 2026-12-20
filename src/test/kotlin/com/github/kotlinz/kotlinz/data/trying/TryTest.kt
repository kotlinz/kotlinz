package com.github.kotlinz.kotlinz.data.trying

import com.github.kotlinz.kotlinz.law.MonadLaw
import com.github.kotlinz.kotlinz.syntax.fx
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

class TryTest : DescribeSpec({
    describe("Try") {
        context("as Monad") {
            val law = MonadLaw(object : TryMonad {})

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

        context("of") {
            it("should be Success when no exception is thrown") {
                Try.of { 1 } shouldBe Try.Success(1)
            }

            it("should be Failure when an exception is thrown") {
                Try.of<Int> { throw IllegalStateException() }.getOrElse(0) shouldBe 0
            }
        }

        context("lifting functions") {
            it("should capture exceptions thrown by a unary function") {
                val parse = { input: String -> input.toInt() }
                val invalid = Try.Success("invalid")

                Try.liftA(parse)(invalid).shouldBeInstanceOf<Try.Failure<Int>>().error.shouldBeInstanceOf<NumberFormatException>()
                Try.liftM(parse)(invalid).shouldBeInstanceOf<Try.Failure<Int>>().error.shouldBeInstanceOf<NumberFormatException>()
            }

            it("should preserve argument order when combining successes") {
                val first = Try.Success(7)
                val second = Try.Success(2)
                val third = Try.Success(3)
                val digits = { x: Int, y: Int, z: Int -> "$x$y$z" }

                Try.liftM2 { x: Int, y: Int -> x - y }(first, second) shouldBe Try.Success(5)
                Try.liftA3(digits)(first, second, third) shouldBe Try.Success("723")
                Try.liftM3(digits)(first, second, third) shouldBe Try.Success("723")
            }

            it("should keep the first failure and skip the ternary function") {
                val first = IllegalArgumentException("first")
                val second = IllegalStateException("second")
                var calls = 0
                val add = { x: Int, y: Int, z: Int ->
                    calls++
                    x + y + z
                }

                Try.liftA3(add)(Try.Success(1), Try.Failure(first), Try.Failure(second)) shouldBe Try.Failure<Int>(first)
                Try.liftM3(add)(Try.Success(1), Try.Failure(first), Try.Failure(second)) shouldBe Try.Failure<Int>(first)
                calls shouldBe 0
            }
        }

        context("applicative composition") {
            it("should combine two successful values in argument order") {
                val subtract = Try.liftA2 { left: Int, right: Int -> left - right }

                subtract(Try.Success(7), Try.Success(2)) shouldBe Try.Success(5)
            }

            it("should keep the first failure without calling the lifted function") {
                val first = IllegalArgumentException("invalid first value")
                val second = IllegalArgumentException("invalid second value")
                var calls = 0
                val add = Try.liftA2 { left: Int, right: Int ->
                    calls++
                    left + right
                }

                add(Try.Failure(first), Try.Failure(second)) shouldBe Try.Failure<Int>(first)
                add(Try.Success(1), Try.Failure(second)) shouldBe Try.Failure<Int>(second)
                calls shouldBe 0
            }

            it("should capture the exception thrown by an applied function") {
                val failure = IllegalStateException("application failed")
                val apply = Try.Success<(Int) -> Int> { throw failure }

                (Try.Success(1) ap apply) shouldBe Try.Failure<Int>(failure)
            }
        }

        context("fx") {
            it("should capture an exception thrown after a successful bind") {
                val failure = IllegalStateException("boom")

                val result = Try.fx<Int> {
                    Try.Success(Unit).bind()
                    throw failure
                }

                result shouldBe Try.Failure<Int>(failure)
            }

            it("should propagate an error thrown by the block") {
                val fatal = AssertionError("boom")

                shouldThrow<AssertionError> { Try.fx<Int> { throw fatal } } shouldBe fatal
            }

            it("should keep the first failure when another bind fails in the catch block") {
                val first = IllegalStateException("first")
                val second = IllegalStateException("second")

                val result = Try.fx {
                    try {
                        Try.Failure<Int>(first).bind()
                    } catch (_: Throwable) {
                        Try.Failure<Int>(second).bind()
                    }
                }

                result shouldBe Try.Failure<Int>(first)
            }

            it("should preserve a caught failed bind after the block returns normally") {
                val boom = IllegalStateException("boom")
                var caught = false
                var cleanups = 0

                val result = Try.fx {
                    try {
                        Try.raiseError<Int>(boom).bind()
                    } catch (_: Throwable) {
                        caught = true
                        42
                    } finally {
                        cleanups++
                    }
                }

                (result.shouldBeInstanceOf<Try.Failure<Int>>().error === boom).shouldBeTrue()
                caught.shouldBeTrue()
                cleanups shouldBe 1
            }

            it("should leave the block suspended after a failed bind through the generic extension") {
                val boom = IllegalStateException("boom")
                var cleanups = 0

                val result = object : TryMonad {}.fx {
                    try {
                        Try.raiseError<Int>(boom).bind()
                    } finally {
                        cleanups++
                    }
                }

                result shouldBe Try.Failure<Int>(boom)
                cleanups shouldBe 0
            }

            it("should preserve the first failed bind when a finalizer also fails to bind") {
                val first = IllegalStateException("first")
                val second = IllegalStateException("second")

                val result = Try.fx {
                    try {
                        Try.Failure<Int>(first).bind()
                    } finally {
                        Try.Failure<Unit>(second).bind()
                    }
                }

                (result.shouldBeInstanceOf<Try.Failure<Int>>().error === first).shouldBeTrue()
            }

            it("should run the finalizer once and skip the rest of the try block after a failed bind") {
                val boom = IllegalStateException("boom")
                var cleanups = 0
                var continued = false

                val result = Try.fx {
                    try {
                        Try.Failure<Int>(boom).bind().also { continued = true }
                    } finally {
                        cleanups++
                    }
                }

                result shouldBe Try.Failure<Int>(boom)
                cleanups shouldBe 1
                continued shouldBe false
            }

            it("should preserve a failed bind through nested finalizers that bind successes") {
                val boom = AssertionError("boom")
                val events = mutableListOf<String>()

                val result = Try.fx {
                    try {
                        Try.Success(Unit).bind()
                        try {
                            Try.Failure<Int>(boom).bind()
                        } finally {
                            events.add(Try.Success("inner").bind())
                        }
                    } finally {
                        events.add("outer")
                    }
                }

                result shouldBe Try.Failure<Int>(boom)
                events shouldBe listOf("inner", "outer")
            }
        }

        context("bind") {
            it("should catch an exception thrown by the function") {
                val result = Try.pure(0) bind { x: Int -> Try.pure(1 / x) }
                (result is Try.Failure).shouldBeTrue()
            }
        }
    }
})
