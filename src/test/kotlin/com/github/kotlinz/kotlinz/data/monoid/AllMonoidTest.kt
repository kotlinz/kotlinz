package com.github.kotlinz.kotlinz.data.monoid

import com.github.kotlinz.kotlinz.law.MonoidLaw
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.group.Semigroup
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class AllMonoidTest : DescribeSpec({
    describe("All Monoid") {
        it("should support band and commutative monoid operations through parent companions") {
            val all = AllMonoid::class.java
            Semigroup.op(all, AllMonoid(false), AllMonoid(false)) shouldBe AllMonoid(false)
            Monoid.op(all, AllMonoid(true), AllMonoid(false)) shouldBe AllMonoid(false)
            Monoid.mzero(all) shouldBe AllMonoid(true)
        }

        val law = MonoidLaw(AllMonoid::class.java)
        it("should satisfy laws") { law.assertSatisfyingMonoidLaw(true.toAllMonoid(), true.toAllMonoid(), false.toAllMonoid()) }
        it("should satisfy laws") { law.assertSatisfyingMonoidLaw(true.toAllMonoid(), false.toAllMonoid(), true.toAllMonoid()) }
        it("should satisfy laws") { law.assertSatisfyingMonoidLaw(false.toAllMonoid(), true.toAllMonoid(), false.toAllMonoid()) }
        it("should satisfy laws") { law.assertSatisfyingMonoidLaw(false.toAllMonoid(), false.toAllMonoid(), true.toAllMonoid()) }
        it("should satisfy laws") { law.assertSatisfyingMonoidLaw(false.toAllMonoid(), false.toAllMonoid(), false.toAllMonoid()) }
        it("should satisfy laws") { law.assertSatisfyingMonoidLaw(true.toAllMonoid(), true.toAllMonoid(), true.toAllMonoid()) }
    }
})
