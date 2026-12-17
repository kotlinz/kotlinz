package com.github.kotlinz.kotlinz.data.ior

import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.identity.IdentityMonad
import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.data.io.IOMonadIO
import com.github.kotlinz.kotlinz.data.iort.IorT
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeMonad
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import com.github.kotlinz.kotlinz.law.IdentityToMaybe
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class IorDictionaryTest : DescribeSpec({
    val warnings = SemigroupOf<String> { a, b -> "$a;$b" }
    val identity = object : IdentityMonad {}
    val first = Ior.both("first", 1)
    fun <B> lift(value: Ior<String, B>) = IorT.fromIor(identity, warnings, value)

    describe("left accumulation in Ior and IorT") {
        listOf(
            Ior.left<String, Int>("stop") to Ior.left<String, Int>("first;stop"),
            Ior.right<String, Int>(2) to Ior.both("first", 2),
            Ior.both("second", 2) to Ior.both("first;second", 2)
        ).forEach { (next, expected) ->
            it("prepends the earlier warning to $next") {
                first.bind(warnings) { next } shouldBe expected
                lift(first).bind { lift(next) }.run shouldBe Identity(expected)
            }
        }

        it("skips the continuation after a pure left") {
            val stop = Ior.left<String, Int>("stop")
            stop.bind<String, Int, Int>(warnings) { error("unexpected continuation") } shouldBe stop
            lift(stop).bind<Int> { error("unexpected continuation") }.run shouldBe Identity(stop)
        }

        it("combines function warnings before argument warnings") {
            val f = Ior.both("function") { x: Int -> x + 1 }
            first.ap(warnings, f) shouldBe Ior.both("function;first", 2)
            lift(first).ap(lift(f)).run shouldBe Identity(Ior.both("function;first", 2))
        }

        it("uses the dictionary for applicative and monadic lifting") {
            val second = Ior.both("second", 2)
            val add = { a: Int, b: Int -> a + b }
            Ior.liftA2(warnings, add)(first, second) shouldBe Ior.both("first;second", 3)
            Ior.liftM2(warnings, add)(first, second) shouldBe Ior.both("first;second", 3)
        }

        it("accumulates warnings in a comprehension") {
            val result = Ior.fx(warnings) {
                val x = first.bind()
                Ior.both("second", x + 1).bind()
            }
            result shouldBe Ior.both("first;second", 2)
        }

        it("uses the dictionary after lifting IO and recovering from an error") {
            val io = object : IOMonadIO {}
            val result = IorT.raiseError<IO.T, String, Int>(io, warnings, "error")
                .handleErrorWith { IorT.both(io, warnings, it, 1) }
                .bind { x -> IorT.liftIO(io, warnings, IO { x + 1 }) }
                .bind { IorT.both(io, warnings, "last", it) }
            IO.narrow(result.run).unsafeRun() shouldBe Ior.both("error;last", 2)
        }

        it("retains the dictionary across lifting and hoisting") {
            val maybe = object : MaybeMonad {}
            val result = IorT.fx(identity, warnings) {
                val x = lift(first).bind()
                x + IorT.lift(identity, warnings, Identity(2)).bind()
            }.hoist(maybe, IdentityToMaybe).bind { IorT.both(maybe, warnings, "last", it) }
            result.run shouldBe Maybe.Just(Ior.both("first;last", 3))
        }

        it("retains the original class across class-backed sequencing") {
            val type = StringMonoid::class.java
            val value = IorT<Identity.T, StringMonoid, Int>(identity, type, Identity(Ior.right(1)))
            value.bind { IorT.pure(identity, type, it) }.type shouldBe type
        }
    }
})
