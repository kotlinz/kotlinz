package com.github.kotlinz.kotlinz.data.maybet

import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.identity.IdentityMonad
import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.data.io.IOMonad
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.listk.ListKMonad
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.law.ObservedMonadLaw
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class MaybeTTest : DescribeSpec({
    describe("MaybeT") {
        val identity = object : IdentityMonad {}
        val io = object : IOMonad {}

        context("as Monad over Identity") {
            val law = ObservedMonadLaw(object : MaybeTMonad<Identity.T> { override val monad = identity }) { (it as MaybeT<*, *>).run }
            val f = { x: Int -> MaybeT.pure(identity, x + 1) }
            val g = { x: Int -> if (x > 2) MaybeT.none(identity) else MaybeT.pure(identity, x * 2) }

            it("should satisfy laws with Just") { law.assertSatisfyingMonadLaw(1, MaybeT.pure(identity, 1), f, g) }
            it("should satisfy laws with None") { law.assertSatisfyingMonadLaw(3, MaybeT.none(identity), f, g) }
        }

        context("as Monad over IO") {
            val transformer = object : MaybeTMonad<IO.T> { override val monad = io }
            val law = ObservedMonadLaw(transformer) { (it as MaybeT<IO.T, *>).run.let { r -> IO.narrow(r).unsafeRun() } }
            val f = { x: Int -> MaybeT.lift(io, IO { x + 1 }) }

            it("should satisfy laws") { law.assertSatisfyingMonadLaw(1, MaybeT.pure(io, 1), f, f) }

            fun checkApplication(function: Maybe<(Int) -> Int>, expected: Maybe<Int>, order: List<String>) {
                val events = mutableListOf<String>()
                val base = object : IOMonad {}
                val wrapped = MaybeT(base, IO { events += "function"; function })
                val argument = MaybeT<IO.T, Int>(base, IO { events += "argument"; Maybe.Just(1) })
                val applied = transformer.ap(wrapped, argument)
                val bound = transformer.bind({ g -> transformer.fmap(g, argument) }, wrapped)

                events shouldBe emptyList<String>()
                listOf(applied, bound).forEach { result ->
                    result.monad shouldBe io
                    IO.narrow(result.run).unsafeRun() shouldBe expected
                    events shouldBe order
                    events.clear()
                }
            }

            it("should skip the argument on None in both ap and bind") {
                checkApplication(Maybe.None(), Maybe.None(), listOf("function"))
            }

            it("should run each effect once in function-first order in both ap and bind") {
                checkApplication(Maybe.Just { it + 1 }, Maybe.Just(2), listOf("function", "argument"))
            }
        }

        context("with primitives") {
            it("should lift an inner value into Just") {
                MaybeT.lift(identity, Identity(1)).run shouldBe Identity(Maybe.Just(1))
            }

            it("should short-circuit on none") {
                val result = MaybeT.none<Identity.T, Int>(identity) bind { MaybeT.pure(identity, it + 1) }
                result.run shouldBe Identity(Maybe.None<Int>())
            }

            it("should apply a wrapped function") {
                (MaybeT.pure(identity, 1) ap MaybeT.pure(identity, { x: Int -> x + 1 })).run shouldBe Identity(Maybe.Just(2))
            }

            it("should fall back with getOrElse") {
                MaybeT.none<Identity.T, Int>(identity).getOrElse(0) shouldBe Identity(0)
            }
        }

        context("fx") {
            it("should bind values over Identity") {
                val result = MaybeT.fx(identity) {
                    val a = MaybeT.lift(identity, Identity(1)).bind()
                    val b = MaybeT.pure(identity, 2).bind()
                    a + b
                }
                result.run shouldBe Identity(Maybe.Just(3))
            }

            it("should short-circuit on None") {
                var reached = false
                val result = MaybeT.fx<Identity.T, Int>(identity) {
                    MaybeT.none<Identity.T, Int>(identity).bind()
                    reached = true
                    1
                }
                result.run shouldBe Identity(Maybe.None<Int>())
                reached shouldBe false
            }

            it("should defer IO effects and allow running repeatedly") {
                var count = 0
                val program = MaybeT.fx(io) { MaybeT.lift(io, IO { count += 1; count }).bind() * 10 }
                count shouldBe 0
                IO.narrow(program.run).unsafeRun() shouldBe Maybe.Just(10)
                IO.narrow(program.run).unsafeRun() shouldBe Maybe.Just(20)
            }
        }

        context("fxReplay") {
            it("should preserve ListK branches in order") {
                val list = object : ListKMonad {}
                val result = MaybeT.fxReplay(list) {
                    MaybeT.lift(list, listKOf(1, 2)).bind() * 10
                }
                ListK.narrow(result.run) shouldBe listKOf(Maybe.Just(10), Maybe.Just(20))
            }
        }
    }
})
