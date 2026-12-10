package com.github.kotlinz.kotlinz.data.trying

import com.github.kotlinz.kotlinz.law.MonadLaw
import com.github.kotlinz.kotlinz.syntax.fx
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

        context("fx") {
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
                val result = Try.pure(1) bind { x: Int -> Try.pure(x / 0) }
                (result is Try.Failure).shouldBeTrue()
            }
        }
    }
})
