package com.github.kotlinz.kotlinz.data.trying

import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.law.MonadErrorLaw
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class TryMonadErrorTest : DescribeSpec({
    describe("Try") {
        val error = IllegalStateException("error")

        context("as MonadError") {
            it("should satisfy laws") { MonadErrorLaw(object : TryMonadError {}).assertSatisfyingMonadErrorLaw(error, 1) }
        }

        context("handleErrorWith") {
            it("should recover from Failure") {
                Try.raiseError<Int>(error) handleErrorWith { Try.pure(0) } shouldBe Try.Success(0)
            }

            it("should recover from an exception thrown by fmap") {
                Try.pure(1) fmap { it / 0 } handleError { -1 } shouldBe Try.Success(-1)
            }
        }

        context("recovery callbacks") {
            val failed = Try.raiseError<Int>(error)
            val callbackError = NumberFormatException("invalid number")

            it("should capture exceptions thrown by handleError and allow further recovery") {
                val result = failed handleError { throw callbackError }
                result shouldBe Try.Failure<Int>(callbackError)
                result handleErrorWith { Try.pure(42) } shouldBe Try.Success(42)
            }

            it("should capture exceptions thrown by handleErrorWith and allow further recovery") {
                val result = failed handleErrorWith { throw callbackError }
                result shouldBe Try.Failure<Int>(callbackError)
                result handleError { 42 } shouldBe Try.Success(42)
            }

            it("should pass through a failure returned by handleErrorWith") {
                val fallback = Try.Failure<Int>(callbackError)
                (failed handleErrorWith { fallback } === fallback) shouldBe true
            }

            it("should skip both callbacks on success") {
                val success = Try.pure(42)
                success handleError { throw AssertionError("unexpected recovery") } shouldBe success
                success handleErrorWith { throw AssertionError("unexpected recovery") } shouldBe success
            }

            it("should propagate errors thrown by either callback") {
                val fatal = AssertionError("recovery failed")
                shouldThrow<AssertionError> { failed handleError { throw fatal } } shouldBe fatal
                shouldThrow<AssertionError> { failed handleErrorWith { throw fatal } } shouldBe fatal
            }
        }

        context("attempt") {
            it("should expose the error as Left") {
                Try.raiseError<Int>(error).attempt() shouldBe Try.Success<Either<Throwable, Int>>(Either.Left(error))
            }
        }
    }
})
