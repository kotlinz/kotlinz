package com.github.kotlinz.kotlinz.data.eval

import com.github.kotlinz.kotlinz.law.MonadLaw
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class EvalTest : DescribeSpec({
    describe("Eval") {
        context("as Monad") {
            val law = MonadLaw(object : EvalMonad {})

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

        context("evaluation") {
            it("should run a successful comprehension once across repeated reads") {
                var runs = 0
                val result = Eval.fx { ++runs }

                runs shouldBe 0
                result.value shouldBe 1
                result.value shouldBe 1
                runs shouldBe 1
            }

            it("should restart a failed comprehension and memoize its successful result") {
                var attempts = 0
                val result = Eval.fx {
                    attempts += 1
                    val value = Eval.now(7).bind()
                    if (attempts == 1) error("transient")
                    value
                }

                attempts shouldBe 0
                shouldThrow<IllegalStateException> { result.value }.message shouldBe "transient"
                attempts shouldBe 1
                result.value shouldBe 7
                result.value shouldBe 7
                attempts shouldBe 2
            }

            it("should defer and memoize the computation") {
                var count = 0
                val eval = Eval.later { count += 1; count } fmap { it * 10 }
                count shouldBe 0
                eval.value shouldBe 10
                eval.value shouldBe 10
                count shouldBe 1
            }

            it("should retry a failed Eval.later thunk and cache its successful result") {
                var attempts = 0
                val result = Eval.later {
                    if (++attempts == 1) error("transient")
                    attempts
                }

                attempts shouldBe 0
                shouldThrow<IllegalStateException> { result.value }.message shouldBe "transient"
                attempts shouldBe 1
                result.value shouldBe 2
                result.value shouldBe 2
                attempts shouldBe 2
            }

            it("should extract the value as Comonad") {
                Eval.now(42).extend { Eval.narrow(it).value + 1 }.extract() shouldBe 43
            }
        }
    }
})
