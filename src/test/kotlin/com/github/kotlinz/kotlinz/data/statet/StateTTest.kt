package com.github.kotlinz.kotlinz.data.statet

import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.identity.IdentityMonad
import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.data.io.IOMonad
import com.github.kotlinz.kotlinz.data.listk.ListKMonad
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeMonad
import com.github.kotlinz.kotlinz.law.MonadStateLaw
import com.github.kotlinz.kotlinz.law.ObservedMonadLaw
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class StateTTest : DescribeSpec({
    describe("StateT") {
        val identity = object : IdentityMonad {}
        val maybe = object : MaybeMonad {}
        val io = object : IOMonad {}
        val instance = object : StateTMonadState<Identity.T, Int> { override val monad = identity }
        val observe = { v: Any? -> (v as StateT<Identity.T, Int, *>).run(3) }

        context("as Monad over Identity") {
            val law = ObservedMonadLaw(instance, observe)
            val f = { x: Int -> StateT<Identity.T, Int, Int>(identity) { s -> Identity(Pair(x + s, s * 2)) } }
            val g = { x: Int -> StateT<Identity.T, Int, Int>(identity) { s -> Identity(Pair(x * s, s + 1)) } }

            it("should satisfy laws") { law.assertSatisfyingMonadLaw(1, StateT.get(identity), f, g) }
        }

        context("as Monad over IO") {
            val law = ObservedMonadLaw(object : StateTMonad<IO.T, Int> { override val monad = io }) { IO.narrow((it as StateT<IO.T, Int, *>).run(3)).unsafeRun() }
            val f = { x: Int -> StateT<IO.T, Int, Int>(io) { s -> IO { Pair(x + s, s + 1) } } }

            it("should satisfy laws") { law.assertSatisfyingMonadLaw(1, StateT.pure(io, 1), f, f) }

            it("should enter the first transition during run and defer the next until IO executes") {
                val events = mutableListOf<String>()
                val first = StateT<IO.T, Int, Int>(io) { state ->
                    events.add("first transition")
                    IO {
                        events.add("effect")
                        Pair(1, state)
                    }
                }
                val program = first bind { value ->
                    events.add("next transition")
                    StateT.pure<IO.T, Int, Int>(io, value + 1)
                }

                events shouldBe emptyList<String>()
                val result = program.run(3)
                events shouldBe listOf("first transition")
                IO.narrow(result).unsafeRun() shouldBe Pair(2, 3)
                events shouldBe listOf("first transition", "effect", "next transition")
            }
        }

        context("as MonadState") {
            it("should satisfy laws") { MonadStateLaw(instance, observe).assertSatisfyingMonadStateLaw(1, 2) { it * 10 } }
        }

        context("with primitives") {
            it("should thread state through get and put") {
                val program = StateT.get<Identity.T, Int>(identity) bind { n -> StateT.put<Identity.T, Int>(identity, n + 1) fmap { n * 10 } }
                program.run(1) shouldBe Identity(Pair(10, 2))
            }

            it("should modify the state") {
                StateT.modify<Identity.T, Int>(identity) { it * 3 }.exec(2) shouldBe Identity(6)
            }

            it("should project the state with gets") {
                StateT.gets<Identity.T, String, Int>(identity) { it.length }.eval("abc") shouldBe Identity(3)
            }

            it("should lift an inner value keeping the state") {
                StateT.lift<Maybe.T, Int, String>(maybe, Maybe.Just("a")).run(5) shouldBe Maybe.Just(Pair("a", 5))
            }

            it("should short-circuit with an inner None") {
                val program = StateT.lift<Maybe.T, Int, Int>(maybe, Maybe.None()) bind { StateT.put<Maybe.T, Int>(maybe, it) }
                program.run(5) shouldBe Maybe.None<Pair<Unit, Int>>()
            }

            it("should skip the argument when the function transition fails") {
                val f = StateT<Maybe.T, Int, (Int) -> Int>(maybe) { Maybe.None() }
                val v = StateT<Maybe.T, Int, Int>(maybe) { error("Unexpected argument transition") }
                (v ap f).run(1) shouldBe Maybe.None<Pair<Int, Int>>()
            }

            it("should run the argument with each function branch's state in ap and bind") {
                val list = object : ListKMonad {}
                val f = StateT(list) { s: Int ->
                    listKOf(Pair({ x: Int -> x + 1 }, s + 1), Pair({ x: Int -> x * 2 }, s + 2))
                }
                val v = StateT(list) { s: Int -> listKOf(Pair(s, s * 10)) }
                val expected = listKOf(Pair(5, 40), Pair(10, 50))

                (v ap f).run(3) shouldBe expected
                (f bind { g -> v fmap g }).run(3) shouldBe expected
            }

            it("should apply a wrapped function") {
                val result = StateT.get<Identity.T, Int>(identity) ap StateT.state(identity) { s: Int -> Pair({ x: Int -> x + s }, s * 2) }
                result.run(3) shouldBe Identity(Pair(9, 6))
            }
        }

        context("fx") {
            it("should thread State over Maybe") {
                val program = StateT.fx<Maybe.T, Int, Int>(maybe) {
                    val n = StateT.get<Maybe.T, Int>(maybe).bind()
                    StateT.put<Maybe.T, Int>(maybe, n + 1).bind()
                    n * 10
                }
                program.run(1) shouldBe Maybe.Just(Pair(10, 2))
                program.run(5) shouldBe Maybe.Just(Pair(50, 6))
            }

            it("should defer IO effects and allow running repeatedly") {
                var count = 0
                val program = StateT.fx<IO.T, Int, Int>(io) {
                    val x = StateT.lift<IO.T, Int, Int>(io, IO { count += 1; count }).bind()
                    StateT.modify<IO.T, Int>(io) { it + x }.bind()
                    x
                }
                count shouldBe 0
                IO.narrow(program.run(10)).unsafeRun() shouldBe Pair(1, 11)
                IO.narrow(program.run(10)).unsafeRun() shouldBe Pair(2, 12)
            }
        }

        context("fxReplay") {
            it("should return each ListK branch with its own state in order") {
                val list = object : ListKMonad {}
                val program = StateT.fxReplay(list) {
                    val a = StateT(list) { s: Int -> listKOf(Pair(1, s + 1), Pair(2, s + 2)) }.bind()
                    a * 10
                }
                program.run(0) shouldBe listKOf(Pair(10, 1), Pair(20, 2))
            }
        }
    }
})
