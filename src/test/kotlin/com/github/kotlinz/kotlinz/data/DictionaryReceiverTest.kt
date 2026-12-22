package com.github.kotlinz.kotlinz.data

import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import com.github.kotlinz.kotlinz.type.group.Monoid
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class DictionaryReceiverTest : DescribeSpec({
    describe("class-backed dictionaries") {
        it("should use one receiver for the monoid identity and repeated combinations") {
            val before = CountingMonoid.constructions
            val monoid = MonoidOf.from(CountingMonoid::class.java)
            CountingMonoid.constructions - before shouldBe 1

            monoid.empty.value shouldBe ""
            (monoid.empty === monoid.empty) shouldBe true
            val first = monoid.combine(monoid.empty, CountingMonoid("a"))
            monoid.combine(first, CountingMonoid("b")).value shouldBe "ab"
            CountingMonoid.constructions - before shouldBe 1
        }

        it("should construct the semigroup receiver on first use and reuse it") {
            val before = CountingMonoid.constructions
            val semigroup = SemigroupOf.from(CountingMonoid::class.java)
            CountingMonoid.constructions shouldBe before

            val first = semigroup.combine(CountingMonoid("a"), CountingMonoid("b"))
            CountingMonoid.constructions - before shouldBe 1
            semigroup.combine(first, CountingMonoid("c")).value shouldBe "abc"
            CountingMonoid.constructions - before shouldBe 1
        }
    }
})

internal class CountingMonoid(val value: String) : Monoid<String, CountingMonoid> {
    constructor() : this("") {
        constructions++
    }

    override fun mzero() = CountingMonoid("")
    override fun op(a: CountingMonoid, b: CountingMonoid) = CountingMonoid(a.value + b.value)

    companion object {
        var constructions = 0
    }
}
