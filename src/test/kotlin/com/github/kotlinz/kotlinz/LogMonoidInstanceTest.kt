package com.github.kotlinz.kotlinz

import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.identity.IdentityMonad
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.data.rws.RWSInstance
import com.github.kotlinz.kotlinz.data.rws.RWSMonadReader
import com.github.kotlinz.kotlinz.data.rws.RWSMonadState
import com.github.kotlinz.kotlinz.data.rws.RWSMonadWriter
import com.github.kotlinz.kotlinz.data.rwst.RWSTInstance
import com.github.kotlinz.kotlinz.data.rwst.RWSTMonadReader
import com.github.kotlinz.kotlinz.data.rwst.RWSTMonadState
import com.github.kotlinz.kotlinz.data.rwst.RWSTMonadWriter
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class LogMonoidInstanceTest : FunSpec({
    val strings = MonoidOf("") { a, b -> a + b }
    val identity = object : IdentityMonad {}

    test("RWS uses the supplied dictionary for plain string logs") {
        with(RWSInstance<Int, String, Int>(strings)) {
            pure(1).run(2, 5) shouldBe Triple(1, 5, "")
            val step = bind({ r -> modify { it + r } }, ask())
            val logged = tell("a") bind { step } bind { writer(3 to "b") }
            fmap({ it * 2 }, logged).run(2, 5) shouldBe Triple(6, 7, "ab")
        }
    }

    test("RWST uses the supplied dictionary for plain string logs") {
        with(RWSTInstance<Identity.T, Int, String, Int>(identity, strings)) {
            pure(1).run(2, 5) shouldBe Identity(Triple(1, 5, ""))
            val step = bind({ r -> modify { it + r } }, ask())
            val logged = tell("a") bind { step } bind { writer(3 to "b") }
            fmap({ it * 2 }, logged).run(2, 5) shouldBe Identity(Triple(6, 7, "ab"))
        }
    }

    test("RWS derives the dictionary from the log class") {
        val instance = object : RWSMonadReader<Int, StringMonoid, Int>, RWSMonadState<Int, StringMonoid, Int>,
            RWSMonadWriter<Int, StringMonoid, Int> {
            override val type = StringMonoid::class.java
        }
        with(instance) {
            pure(1).run(2, 5) shouldBe Triple(1, 5, StringMonoid(""))
            val step = bind({ r -> modify { it + r } }, ask())
            val logged = tell(StringMonoid("a")) bind { step } bind { writer(3 to StringMonoid("b")) }
            fmap({ it * 2 }, logged).run(2, 5) shouldBe Triple(6, 7, StringMonoid("ab"))
        }
    }

    test("RWST derives the dictionary from the log class") {
        val instance = object : RWSTMonadReader<Identity.T, Int, StringMonoid, Int>,
            RWSTMonadState<Identity.T, Int, StringMonoid, Int>, RWSTMonadWriter<Identity.T, Int, StringMonoid, Int> {
            override val monad = identity
            override val type = StringMonoid::class.java
        }
        with(instance) {
            pure(1).run(2, 5) shouldBe Identity(Triple(1, 5, StringMonoid("")))
            val step = bind({ r -> modify { it + r } }, ask())
            val logged = tell(StringMonoid("a")) bind { step } bind { writer(3 to StringMonoid("b")) }
            fmap({ it * 2 }, logged).run(2, 5) shouldBe Identity(Triple(6, 7, StringMonoid("ab")))
        }
    }
})
