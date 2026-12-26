package com.github.kotlinz.kotlinz.data.accumt

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.K2
import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.identity.IdentityMonad
import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.data.io.IOMonadIO
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeMonad
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.law.IdentityToMaybe
import com.github.kotlinz.kotlinz.type.group.Monoid
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class AccumTMonoidOfTest : DescribeSpec({
    describe("AccumT output dictionaries") {
        val identity = object : IdentityMonad {}
        val maybe = object : MaybeMonad {}
        val append = MonoidOf("") { a, b -> a + b }
        val prepend = MonoidOf("") { a, b -> b + a }

        it("uses an explicit String dictionary for pure, bind and lift") {
            val instance = object : AccumTMonadTransWithMonoid<Identity.T, String> {
                override val monad = identity
                override val logMonoid = prepend
            }
            instance.pure(1).run(">") shouldBe Identity(Pair(1, ""))
            instance.lift(Identity(2)).run(">") shouldBe Identity(Pair(2, ""))
            val first = AccumT.add(identity, prepend, "a")
            val program = instance.bind({ AccumT.accum(identity, prepend) { Pair(it, "b") } }, first)
            program.run(">") shouldBe Identity(Pair("a>", "ba"))
        }

        it("lifts base and IO computations without adding String output") {
            val lifted = AccumT.lift(identity, append, Identity(42))
            val liftedIO = AccumT.liftIO(object : IOMonadIO {}, append, IO { 42 })
            lifted.run(">") shouldBe Identity(Pair(42, ""))
            IO.narrow(liftedIO.run(">")).unsafeRun() shouldBe Pair(42, "")
        }

        it("reads the full accumulator and returns only new output") {
            val program = AccumT.add(identity, append, "a") bind { AccumT.look(identity, append) }
            program.run(">") shouldBe Identity(Pair(">a", "a"))
        }

        it("keeps each dictionary's combination order through mapping and hoisting") {
            fun program(strings: MonoidOf<String>): AccumT<Maybe.T, String, String> {
                val first = AccumT(identity, strings) { Identity(Pair("b", "a")) }
                val mapped = first fmap { it.uppercase() }
                return mapped.hoist(maybe, IdentityToMaybe) bind { next ->
                    AccumT.add(maybe, strings, next) bind { AccumT.look(maybe, strings) }
                }
            }

            program(append).run(">") shouldBe Maybe.Just(Pair(">aB", "aB"))
            program(prepend).run(">") shouldBe Maybe.Just(Pair("Ba>", "Ba"))
        }

        it("uses the dictionary identity for pure, reads and lifts") {
            val product = MonoidOf(1) { a, b -> a * b }
            val io = object : IOMonadIO {}
            AccumT.pure(identity, product, 3).run(2) shouldBe Identity(Pair(3, 1))
            AccumT.look(identity, product).run(2) shouldBe Identity(Pair(2, 1))
            AccumT.lift(identity, product, Identity(3)).run(2) shouldBe Identity(Pair(3, 1))
            IO.narrow(AccumT.liftIO(io, product, IO { 3 }).run(2)).unsafeRun() shouldBe Pair(3, 1)
        }

        it("threads output through fx and join") {
            val nested = AccumT.fx<Identity.T, String, K1<K2<AccumT.T, Identity.T, String>, String>>(identity, prepend) {
                AccumT.add(identity, prepend, "a").bind()
                AccumT.accum(identity, prepend) { Pair(it, "b") }
            }
            AccumT.join(identity, prepend, nested).run(">") shouldBe Identity(Pair("a>", "ba"))
        }

        it("supports callers compiled with Monoid parameters for eval and exec") {
            val program = AccumT.look(identity, StringMonoid::class.java)
            val start = StringMonoid(">")
            program.javaClass.getMethod("eval", Monoid::class.java).invoke(program, start) shouldBe Identity(start)
            program.javaClass.getMethod("exec", Monoid::class.java).invoke(program, start) shouldBe Identity(StringMonoid(""))
        }

        it("preserves the legacy class token through mapping and hoisting") {
            val type = StringMonoid::class.java
            val first = AccumT(identity, type) { Identity(Pair(1, StringMonoid("a"))) }
            val mapped = first fmap { it + 1 }
            mapped.hoist(maybe, IdentityToMaybe).type shouldBe type
            AccumT.look(identity, type).type shouldBe type
        }
    }
})
