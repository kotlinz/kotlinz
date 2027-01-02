package com.github.kotlinz.kotlinz.data.accumt

import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.identity.IdentityMonad
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.transformation.NaturalTransformation
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class AccumTTransformationTest : DescribeSpec({
    describe("Generic AccumT transformations") {
        val identity = object : IdentityMonad {}
        val nt = NaturalTransformation.identity<Identity.T>()
        val append = MonoidOf("") { a, b -> a + b }
        val prepend = MonoidOf("") { a, b -> b + a }
        val source = AccumT.add(identity, prepend, "a")

        fun <W> functor(dictionary: MonoidOf<W>) = object : AccumTFunctorWithMonoid<Identity.T, W> {
            override val monad = identity
            override val logMonoid = dictionary
        }

        fun <W> mFunctor(dictionary: MonoidOf<W>) = object : AccumTMFunctorWithMonoid<Identity.T, Identity.T, W> {
            override val target = identity
            override val logMonoid = dictionary
        }

        fun observe(first: AccumT<Identity.T, String, Unit>) =
            (first bind { AccumT.add(identity, prepend, "b") } bind { AccumT.look(identity, prepend) }).run(">")

        it("preserves the source combination order through identity fmap") {
            observe(functor(append).fmap({ it }, source)) shouldBe Identity(Pair("ba>", "ba"))
        }

        it("preserves the source combination order through identity hoist") {
            observe(mFunctor(append).hoist(nt, source)) shouldBe Identity(Pair("ba>", "ba"))
        }

        it("preserves the source class token with dictionary-backed instances") {
            val type = StringMonoid::class.java
            val first = AccumT.look(identity, type)
            val dictionary = MonoidOf.from(type)
            functor(dictionary).fmap({ it }, first).type shouldBe type
            mFunctor(dictionary).hoist(nt, first).type shouldBe type
        }
    }
})
