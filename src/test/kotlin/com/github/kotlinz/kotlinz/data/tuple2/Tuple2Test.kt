package com.github.kotlinz.kotlinz.data.tuple2

import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.law.ApplicativeLaw
import com.github.kotlinz.kotlinz.law.BifunctorLaw
import com.github.kotlinz.kotlinz.law.ComonadLaw
import com.github.kotlinz.kotlinz.law.FunctorLaw
import com.github.kotlinz.kotlinz.law.MonadLaw
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe

class Tuple2Test : DescribeSpec({
    describe("Tuple2") {
        val type = StringMonoid::class.java
        val monad = object : Tuple2Monad<StringMonoid> { override val type = type }
        val tuple = Tuple2(StringMonoid("a"), 3)

        context("as Foldable1") {
            it("should fold only the second component with the first type fixed") {
                val tupleFoldable = object : Tuple2Foldable1<String> {}
                tupleFoldable.foldl(0, Int::plus, Tuple2("tag", 2)) shouldBe 2
            }
        }

        context("as Functor") {
            val law = FunctorLaw(object : Tuple2Functor<String> {})

            it("should satisfy laws") { law.assertSatisfyingFunctorLaw(Tuple2("env", 3), { it + 1 }, { it * 2 }) }
        }

        context("as Comonad") {
            val law = ComonadLaw(object : Tuple2Comonad<String> {})
            val w = Tuple2("env", 3)

            it("should satisfy laws") { law.assertSatisfyingComonadLaw(w) }

            it("should read the environment with extend") {
                w.extend { Tuple2.narrow(it).let { t -> t.first.length + t.second } }.extract() shouldBe 6
            }
        }

        context("as Applicative") {
            val law = ApplicativeLaw(monad)
            val u = Tuple2<StringMonoid, (String) -> Int>(StringMonoid("u")) { it.length }
            val v = Tuple2<StringMonoid, (Int) -> String>(StringMonoid("v")) { it.toString() }

            it("should satisfy laws") { law.assertSatisfyingApplicativeLaw(tuple, 1, u, v) { it.toString() } }
        }

        context("as Monad") {
            val law = MonadLaw(monad)
            val f = { x: Int -> Tuple2(StringMonoid("f"), x + 1) }
            val g = { x: Int -> Tuple2(StringMonoid("g"), x * 2) }

            it("should satisfy laws with pure") { law.assertSatisfyingMonadLaw("Monad Law") }
            it("should satisfy left identity") { law.leftIdentity(1, f).shouldBeTrue() }
            it("should satisfy right identity") { law.rightIdentity(tuple).shouldBeTrue() }
            it("should satisfy associativity") { law.associativity(tuple, f, g).shouldBeTrue() }

            it("should accumulate the first element") {
                tuple.bind(type, f).bind(type, g) shouldBe Tuple2(StringMonoid("afg"), 8)
            }
        }

        context("lifting functions") {
            val second = Tuple2(StringMonoid("b"), 2)
            val third = Tuple2(StringMonoid("c"), 1)

            it("should preserve the first component when lifting a unary function") {
                Tuple2.liftA(type, Int::toString)(tuple) shouldBe Tuple2(StringMonoid("a"), "3")
                Tuple2.liftM(type, Int::toString)(tuple) shouldBe Tuple2(StringMonoid("a"), "3")
            }

            it("should combine first components in argument order when lifting a binary function") {
                val subtract = { x: Int, y: Int -> x - y }
                Tuple2.liftA2(type, subtract)(tuple, second) shouldBe Tuple2(StringMonoid("ab"), 1)
                Tuple2.liftM2(type, subtract)(tuple, second) shouldBe Tuple2(StringMonoid("ab"), 1)
            }

            it("should preserve the order of both components when lifting a ternary function") {
                val digits = { x: Int, y: Int, z: Int -> "$x$y$z" }
                Tuple2.liftA3(type, digits)(tuple, second, third) shouldBe Tuple2(StringMonoid("abc"), "321")
                Tuple2.liftM3(type, digits)(tuple, second, third) shouldBe Tuple2(StringMonoid("abc"), "321")
            }
        }

        context("as Bifunctor") {
            val law = BifunctorLaw(object : Tuple2Bifunctor {})

            it("should satisfy laws") { law.assertSatisfyingBifunctorLaw(Tuple2("a", 1), { it + "!" }, { it.uppercase() }, { it + 1 }, { it * 2 }) }

            it("should map both elements") {
                Tuple2("a", 1).bimap({ it.length }, { it.toString() }) shouldBe Tuple2(1, "1")
            }
        }

        context("conversion") {
            it("should convert to and from Pair") {
                Pair(1, "x").toTuple2() shouldBe Tuple2(1, "x")
                Tuple2(1, "x").toPair() shouldBe Pair(1, "x")
            }
        }
    }
})
