package com.github.kotlinz.kotlinz.type

import com.github.kotlinz.kotlinz.data.ior.Ior
import com.github.kotlinz.kotlinz.data.tuple2.Tuple2
import com.github.kotlinz.kotlinz.type.group.Monoid
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class BifoldableTest : DescribeSpec({
    describe("class-backed bifoldMap") {
        it("should construct one receiver and combine Tuple2 components in order") {
            val before = CountingMonoid.constructions
            val result = Tuple2("a", "b").bifoldMap(CountingMonoid::class.java, ::CountingMonoid, ::CountingMonoid)

            result.value shouldBe "ab"
            CountingMonoid.constructions - before shouldBe 1
        }

        it("should construct one receiver and combine Ior.Both components in order") {
            val before = CountingMonoid.constructions
            val result = Ior.both("a", "b").bifoldMap(CountingMonoid::class.java, ::CountingMonoid, ::CountingMonoid)

            result.value shouldBe "ab"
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
