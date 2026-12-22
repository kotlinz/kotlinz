package com.github.kotlinz.kotlinz.data.iort

import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.identity.IdentityMonad
import com.github.kotlinz.kotlinz.data.ior.Ior
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import com.github.kotlinz.kotlinz.type.transformation.NaturalTransformation
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class IorTMFunctorTest : DescribeSpec({
    describe("identity hoisting") {
        val identity = object : IdentityMonad {}
        val nt = NaturalTransformation.identity<Identity.T>()
        val legacy = object : IorTMFunctor<Identity.T, Identity.T, StringMonoid> {
            override val target = identity
            override val type = StringMonoid::class.java
        }

        it("preserves reverse accumulation through member and class-backed hoisting") {
            val reverse = SemigroupOf<StringMonoid> { a, b -> StringMonoid(b.value + a.value) }
            val source = IorT.both(identity, reverse, StringMonoid("a"), 1)

            listOf(source.hoist(identity, nt), legacy.hoist(nt, source)).forEach { hoisted ->
                shouldThrow<IllegalStateException> { hoisted.type }
                val result = hoisted bind { IorT.both(identity, reverse, StringMonoid("b"), it + 1) }
                result.run shouldBe Identity(Ior.Both(StringMonoid("ba"), 2))
            }
        }

        it("retains the source class and semigroup for class-backed values") {
            val source = IorT.both(identity, legacy.type, StringMonoid("a"), 1)
            val hoisted = legacy.hoist(nt, source)

            hoisted.type shouldBe source.type
            hoisted.semigroup shouldBe source.semigroup
            val result = hoisted bind { IorT.both(identity, legacy.type, StringMonoid("b"), it + 1) }
            result.run shouldBe Identity(Ior.Both(StringMonoid("ab"), 2))
        }

        it("hoists plain String warnings without a class token") {
            val functor = object : IorTMFunctorOf<Identity.T, Identity.T, String> {
                override val target = identity
            }
            val reverse = SemigroupOf<String> { a, b -> b + a }
            val hoisted = functor.hoist(nt, IorT.both(identity, reverse, "a", 1))

            val result = hoisted bind { IorT.both(identity, reverse, "b", it + 1) }
            result.run shouldBe Identity(Ior.Both("ba", 2))
        }
    }
})
