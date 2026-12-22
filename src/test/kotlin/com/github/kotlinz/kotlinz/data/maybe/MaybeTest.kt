package com.github.kotlinz.kotlinz.data.maybe

import com.github.kotlinz.kotlinz.law.MonadLaw
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import java.lang.reflect.Modifier

class MaybeTest : DescribeSpec({
    describe("Maybe") {
        it("should store only the payload on Maybe values") {
            fun instanceFields(type: Class<*>) = type.declaredFields
                .filterNot { Modifier.isStatic(it.modifiers) }
                .map { it.name }

            instanceFields(Maybe::class.java) shouldBe emptyList<String>()
            instanceFields(Maybe.None::class.java) shouldBe emptyList<String>()
            instanceFields(Maybe.Just::class.java) shouldBe listOf("value")
        }

        context("as Monad") {
            val law = MonadLaw(object : MaybeMonad {})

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

        context("applicative lifting") {
            it("should apply lifted functions to present values in argument order") {
                Maybe.liftA { n: Int -> -n }(Maybe.Just(2)) shouldBe Maybe.Just(-2)
                Maybe.liftA2 { a: Int, b: Int -> "$a:$b" }(Maybe.Just(2), Maybe.Just(3)) shouldBe Maybe.Just("2:3")
                Maybe.liftA3 { a: Int, b: Int, c: Int -> "$a:$b:$c" }(
                    Maybe.Just(2), Maybe.Just(3), Maybe.Just(5)
                ) shouldBe Maybe.Just("2:3:5")
            }

            it("should return None without calling the lifted function when any argument is missing") {
                val missing = Maybe.None<Int>()
                val present = Maybe.Just(2)
                val unary = Maybe.liftA<Int, Int> { error("Unexpected function call") }
                val binary = Maybe.liftA2<Int, Int, Int> { _, _ -> error("Unexpected function call") }
                val ternary = Maybe.liftA3<Int, Int, Int, Int> { _, _, _ -> error("Unexpected function call") }

                unary(missing) shouldBe missing
                binary(missing, present) shouldBe missing
                binary(present, missing) shouldBe missing
                ternary(missing, present, present) shouldBe missing
                ternary(present, missing, present) shouldBe missing
                ternary(present, present, missing) shouldBe missing
            }
        }
    }
})
