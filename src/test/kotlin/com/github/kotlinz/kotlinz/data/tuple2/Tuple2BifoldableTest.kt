package com.github.kotlinz.kotlinz.data.tuple2

import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoid.toStringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.law.BifoldableLaw
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class Tuple2BifoldableTest : DescribeSpec({
    describe("Tuple2") {
        context("as Bifoldable") {
            val law = BifoldableLaw(object : Tuple2Bifoldable {})
            val tuple = Tuple2("a", 1)

            it("should satisfy laws") { law.assertSatisfyingBifoldableLaw(tuple) }

            it("should reconstruct the left-to-right component order with both folds") {
                tuple.bifoldLeft("", { acc, s -> acc + s }, { acc, i -> acc + i }) shouldBe "a1"
                tuple.bifoldRight("", { s, acc -> s + acc }, { i, acc -> "$i$acc" }) shouldBe "a1"
            }

            it("should invoke bifoldLeft callbacks from left to right") {
                val seen = mutableListOf<String>()
                tuple.bifoldLeft(Unit, { _, s -> seen += s }, { _, i -> seen += i.toString() })
                seen shouldBe listOf("a", "1")
            }

            it("should invoke bifoldRight callbacks from right to left") {
                val seen = mutableListOf<String>()
                tuple.bifoldRight(Unit, { s, _ -> seen += s }, { i, _ -> seen += i.toString() })
                seen shouldBe listOf("1", "a")
            }

            it("should bifoldMap into a plain string using a monoid dictionary") {
                val strings = MonoidOf("") { a, b -> a + b }
                tuple.bifoldMap(strings, { it }, { "#$it" }) shouldBe "a#1"
            }

            it("should bifoldMap into a monoid") {
                tuple.bifoldMap(StringMonoid::class.java, { it.toStringMonoid() }, { "#$it".toStringMonoid() }) shouldBe "a#1".toStringMonoid()
            }
        }
    }
})
