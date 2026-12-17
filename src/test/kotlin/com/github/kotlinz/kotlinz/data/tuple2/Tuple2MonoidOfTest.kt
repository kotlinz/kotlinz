package com.github.kotlinz.kotlinz.data.tuple2

import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.law.ApplicativeLaw
import com.github.kotlinz.kotlinz.law.MonadLaw
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe

class Tuple2MonoidOfTest : DescribeSpec({
    describe("Tuple2 with a monoid dictionary") {
        val concat = MonoidOf("") { a, b -> a + b }
        val tuple = Tuple2("a", 1)
        val instance = Tuple2.instance(concat)

        it("uses the supplied identity for pure") {
            Tuple2.pure(concat, 3) shouldBe Tuple2("", 3)
            Tuple2.pure(MonoidOf(1, Int::times), 3) shouldBe Tuple2(1, 3)
        }

        it("appends the result log in bind") {
            tuple.bind(concat) { Tuple2("b", it + 1) } shouldBe Tuple2("ab", 2)
        }

        it("combines the function log before the argument log in ap") {
            tuple.ap(concat, Tuple2("f") { x: Int -> x * 2 }) shouldBe Tuple2("fa", 2)
        }

        it("combines the outer log before the inner log in join") {
            Tuple2.join(concat, Tuple2("outer", tuple)) shouldBe Tuple2("outera", 1)
        }

        it("accumulates logs in binding order in fx") {
            val result = Tuple2.fx(concat) {
                val a = tuple.bind()
                val b = Tuple2("b", 2).bind()
                a + b
            }
            result shouldBe Tuple2("ab", 3)
        }

        it("satisfies the applicative laws") {
            val u = Tuple2("u") { x: String -> x.length }
            val v = Tuple2("v") { x: Int -> x.toString() }
            ApplicativeLaw(instance).assertSatisfyingApplicativeLaw(tuple, 1, u, v) { it.toString() }
        }

        it("satisfies the monad laws") {
            val law = MonadLaw(instance)
            val f = { x: Int -> Tuple2("f", x + 1) }
            val g = { x: Int -> Tuple2("g", x * 2) }
            law.leftIdentity(1, f).shouldBeTrue()
            law.rightIdentity(tuple).shouldBeTrue()
            law.associativity(tuple, f, g).shouldBeTrue()
        }
    }
})
