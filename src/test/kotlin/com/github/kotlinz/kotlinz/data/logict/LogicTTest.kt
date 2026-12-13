package com.github.kotlinz.kotlinz.data.logict

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.identity.IdentityMonad
import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.data.io.IOMonad
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.listk.ListKMonad
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeMonad
import com.github.kotlinz.kotlinz.law.ObservedMonadLaw
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import java.util.LinkedList

private typealias L = K1<LogicT.T, Identity.T>

class LogicTTest : DescribeSpec({
    describe("LogicT") {
        val instance = object : LogicTMonadLogic<Identity.T> { override val monad = Logic.monad }
        val observe = { v: K1<L, *> -> LogicT.narrow(v).observeAll() }

        context("lift") {
            it("should collect a singleton list in each ListK branch") {
                val base = object : ListKMonad {}
                val lifted = LogicT.lift(base, listKOf(1, 2))
                ListK.narrow(lifted.observeAllT()).value shouldBe listOf(listOf(1), listOf(2))
            }

            it("should collect a singleton list over Identity") {
                val lifted = LogicT.lift(Logic.monad, Identity(1))
                Identity.narrow(lifted.observeAllT()) shouldBe Identity(listOf(1))
            }
        }

        context("as Monad") {
            val law = ObservedMonadLaw(instance, observe)
            val f = { x: Int -> Logic.of(x, x + 1) }
            val g = { x: Int -> if (x % 2 == 0) Logic.pure(x * 10) else Logic.empty() }

            it("should satisfy laws with several results") { law.assertSatisfyingMonadLaw(1, Logic.of(1, 2, 3), f, g) }
            it("should satisfy laws with no result") { law.assertSatisfyingMonadLaw(2, Logic.empty(), f, g) }
        }

        context("as Monad over IO") {
            val io = object : IOMonad {}
            val law = ObservedMonadLaw(object : LogicTMonad<IO.T> { override val monad = io }) {
                IO.narrow(LogicT.narrow(it).observeAllT()).unsafeRun()
            }
            val f = { x: Int -> LogicT.lift(io, IO { x + 1 }) orElse LogicT.pure(io, x) }

            it("should satisfy laws") { law.assertSatisfyingMonadLaw(1, LogicT.of(io, 1, 2), f, f) }
        }

        context("fromList") {
            it("should preserve the original order across observations after the input changes") {
                val values = LinkedList(listOf(3, null, 1, 3))
                val search = LogicT.fromList(Logic.monad, values)
                values[0] = 9
                values.clear()

                Identity.narrow(search.observeT()).value shouldBe Maybe.Just(3)
                Identity.narrow(search.observeManyT(2)).value shouldBe listOf(3, null)
                repeat(2) {
                    Identity.narrow(search.observeAllT()).value shouldBe listOf(3, null, 1, 3)
                }
            }

            it("should preserve an empty snapshot after the input grows") {
                val values = mutableListOf<Int>()
                val search = LogicT.fromList(Logic.monad, values)
                values.add(1)

                Identity.narrow(search.observeT()).value shouldBe Maybe.None<Int>()
                Identity.narrow(search.observeAllT()).value shouldBe emptyList<Int>()
            }

            it("should replay the same remainder after splitting") {
                val search = LogicT.fromList(Logic.monad, listOf(1, 2, 3))
                val split = search.msplit().observeAll().single() as Maybe.Just

                split.value.first shouldBe 1
                repeat(2) { observe(split.value.second) shouldBe listOf(2, 3) }
            }
        }

        context("transformer observers") {
            it("should collect all 100,000 Identity results in order") {
                val values = (0 until 100_000).toList()
                val search = LogicT.fromList(Logic.monad, values)

                Identity.narrow(search.observeAllT()).value shouldBe values
            }

            it("should collect 100,000 Identity results without evaluating the deferred tail") {
                val values = (0 until 100_000).toList()
                var evaluated = false
                val search = LogicT.fromList(Logic.monad, values) orElse Logic.defer {
                    evaluated = true
                    Logic.pure(-1)
                }

                Identity.narrow(search.observeManyT(values.size)).value shouldBe values
                evaluated shouldBe false
            }

            it("should use at most a linear number of base binds for bounded observation") {
                var binds = 0
                val base = object : IdentityMonad {
                    override fun <A, B> bind(f: (A) -> K1<Identity.T, B>, v: K1<Identity.T, A>): Identity<B> {
                        binds++
                        return super.bind(f, v)
                    }
                }
                val values = (0 until 64).toList()

                Identity.narrow(LogicT.fromList(base, values).observeManyT(values.size)).value shouldBe values
                (binds <= 2 * values.size) shouldBe true
            }

            it("should collect Maybe results in search order") {
                val maybe = object : MaybeMonad {}
                val values = (0 until 64).toList()
                val search = LogicT.fromList(maybe, values)

                Maybe.narrow(search.observeAllT()) shouldBe Maybe.Just(values)
                Maybe.narrow(search.observeManyT(32)) shouldBe Maybe.Just(values.take(32))
                Maybe.narrow(search.observeManyT(65)) shouldBe Maybe.Just(values)
            }

            it("should collect independent result lists for each ListK branch") {
                val list = object : ListKMonad {}
                val search = LogicT.pure(list, 1) orElse LogicT.lift(list, listKOf(2, 3)) orElse LogicT.pure(list, 4)

                ListK.narrow(search.observeAllT()) shouldBe listKOf(listOf(1, 2, 4), listOf(1, 3, 4))
                ListK.narrow(search.observeManyT(2)) shouldBe listKOf(listOf(1, 2), listOf(1, 3))
            }

            it("should leave the next branch unevaluated at the observation limit") {
                val io = object : IOMonad {}
                val evaluated = mutableListOf<Int>()
                val search = LogicT.lift(io, IO { 1.also(evaluated::add) }) orElse
                    LogicT.lift(io, IO { 2.also(evaluated::add) })

                val observed = IO.narrow(search.observeManyT(1))
                evaluated shouldBe emptyList<Int>()
                observed.unsafeRun() shouldBe listOf(1)
                evaluated shouldBe listOf(1)
            }
        }

        context("as MonadPlus") {
            val a = Logic.of(1, 2)
            val b = Logic.of(3)
            val c = Logic.empty<Int>()

            it("should satisfy Alternative laws") {
                listOf(a, b, c).forEach { m ->
                    observe(instance.orElse(instance.empty(), m)) shouldBe observe(m)
                    observe(instance.orElse(m, instance.empty())) shouldBe observe(m)
                }
                observe(instance.orElse(instance.orElse(a, b), c)) shouldBe observe(instance.orElse(a, instance.orElse(b, c)))
            }

            it("should preserve input IO effects when binding to mzero") {
                val io = object : IOMonad {}
                val effectful = object : LogicTMonadPlus<IO.T> { override val monad = io }
                var calls = 0
                val source = LogicT.lift(io, IO { ++calls })
                val discarded = effectful.bind({ _: Int -> effectful.mzero<Int>() }, source)

                IO.narrow(effectful.mzero<Int>().observeAllT()).unsafeRun() shouldBe emptyList<Int>()
                calls shouldBe 0
                IO.narrow(discarded.observeAllT()).unsafeRun() shouldBe emptyList<Int>()
                calls shouldBe 1
            }

            it("should satisfy zero laws") {
                observe(instance.bind({ x: Int -> Logic.pure(x) }, instance.mzero<Int>())) shouldBe listOf()
                observe(instance.bind({ _: Int -> instance.mzero<Int>() }, a)) shouldBe listOf()
            }
        }

        context("as MonadLogic") {
            it("should drain a list in order with a linear number of base binds") {
                var binds = 0
                val base = object : IdentityMonad {
                    override fun <A, B> bind(f: (A) -> K1<Identity.T, B>, v: K1<Identity.T, A>): Identity<B> {
                        binds++
                        return super.bind(f, v)
                    }
                }
                val values = (0 until 64).toList()
                val exhausted = values.fold(LogicT.fromList(base, values)) { search, expected ->
                    val (value, remainder) = ((search.msplit().observe() as Maybe.Just).value as Maybe.Just).value
                    value shouldBe expected
                    LogicT.narrow(remainder)
                }
                exhausted.msplit().observe() shouldBe Maybe.Just(Maybe.None())
                (binds <= 2 * (values.size + 1)) shouldBe true
            }

            it("should defer later effects and replay a split remainder") {
                val io = object : IOMonad {}
                val evaluated = mutableListOf<Int>()
                val search = (1..3).map { value -> LogicT.lift(io, IO { value.also(evaluated::add) }) }
                    .reduce { left, right -> left orElse right }

                val split = IO.narrow(search.msplit().observeT())
                evaluated shouldBe emptyList<Int>()
                val (first, rest) = ((split.unsafeRun() as Maybe.Just).value as Maybe.Just).value
                first shouldBe 1
                evaluated shouldBe listOf(1)

                val splitRest = IO.narrow(LogicT.narrow(rest).msplit().observeT())
                repeat(2) {
                    val (second, _) = ((splitRest.unsafeRun() as Maybe.Just).value as Maybe.Just).value
                    second shouldBe 2
                }
                evaluated shouldBe listOf(1, 2, 2)
            }

            it("should preserve independent base branches when splitting a remainder") {
                val base = object : ListKMonad {}
                val search = LogicT.pure(base, 0) orElse
                    (LogicT.lift(base, listKOf(1, 2)) bind { LogicT.of(base, it, it * 10) })
                val first = ListK.narrow(search.msplit().observeT()).value.single() as Maybe.Just
                val (value, remainder) = (first.value as Maybe.Just).value
                value shouldBe 0

                val rest = ListK.narrow(LogicT.narrow(remainder).msplit().observeT()).value
                rest.map { branch ->
                    val (head, tail) = ((branch as Maybe.Just).value as Maybe.Just).value
                    head to ListK.narrow(LogicT.narrow(tail).observeAllT()).value
                } shouldBe listOf(1 to listOf(listOf(10)), 2 to listOf(listOf(20)))
            }

            it("should split an empty search into None") {
                Logic.empty<Int>().msplit().observeAll() shouldBe listOf(Maybe.None())
            }

            it("should split off the first result") {
                val split = (Logic.pure(1) orElse Logic.of(2, 3)).msplit().observeAll().single() as Maybe.Just
                split.value.first shouldBe 1
                observe(split.value.second) shouldBe listOf(2, 3)
            }
        }
    }
})
