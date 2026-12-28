package com.github.kotlinz.kotlinz.data.identity

import com.github.kotlinz.kotlinz.law.MonadLaw
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class IdentityTest : DescribeSpec({
    describe("Identity") {
        context("as Monad") {
            val law = MonadLaw(object : IdentityMonad {})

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

        context("lifting functions") {
            val first = Identity(7)
            val second = Identity(2)
            val third = Identity(3)
            val negate = { n: Int -> -n }
            val subtract = { a: Int, b: Int -> a - b }
            val digits = { a: Int, b: Int, c: Int -> "$a$b$c" }

            it("should return concrete Identity values from applicative lifting") {
                val negated: Identity<Int> = Identity.liftA(negate)(first)
                val difference: Identity<Int> = Identity.liftA2(subtract)(first, second)
                val combined: Identity<String> = Identity.liftA3(digits)(first, second, third)

                negated shouldBe Identity(-7)
                difference shouldBe Identity(5)
                combined shouldBe Identity("723")
            }

            it("should pass values to monadically lifted functions in argument order") {
                Identity.liftM(negate)(first) shouldBe Identity(-7)
                Identity.liftM2(subtract)(first, second) shouldBe Identity(5)
                Identity.liftM3(digits)(first, second, third) shouldBe Identity("723")
            }
        }

        context("as MonadZip") {
            it("should pair values in order and recover both inputs with munzip") {
                val first = Identity("count")
                val second = Identity(42)

                val zipped = first mzip second

                zipped shouldBe Identity("count" to 42)
                Identity.munzip(zipped) shouldBe (first to second)
            }

            it("should apply the mzipWith function once in receiver-first order") {
                var calls = 0
                val difference = Identity(10).mzipWith(Identity(3)) { left, right ->
                    calls++
                    left - right
                }

                difference shouldBe Identity(7)
                calls shouldBe 1
            }
        }
    }
})
