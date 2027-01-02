package com.github.kotlinz.kotlinz.data.logict

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.data.io.IOMonadIO
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

private fun nats(n: Int): LogicT<Identity.T, Int> = Logic.pure(n) orElse Logic.defer { nats(n + 1) }
private fun repeatOf(x: Int): LogicT<Identity.T, Int> = Logic.pure(x) orElse Logic.defer { repeatOf(x) }

class LogicTest : DescribeSpec({
    describe("Logic") {
        context("observation") {
            it("should observe the first, some or all results") {
                Logic.of(1, 2, 3).observe() shouldBe Maybe.Just(1)
                Logic.empty<Int>().observe() shouldBe Maybe.None()
                Logic.of(1, 2, 3).observeMany(2) shouldBe listOf(1, 2)
                Logic.of(1, 2, 3).observeAll() shouldBe listOf(1, 2, 3)
            }

            it("should take from infinite searches lazily") {
                nats(0).observeMany(5) shouldBe listOf(0, 1, 2, 3, 4)
                (nats(0) bind { if (it % 3 == 0) Logic.pure(it) else Logic.empty() }).observeMany(3) shouldBe listOf(0, 3, 6)
            }

            it("should collect 100,000 results in order") {
                val expected = (0 until 100_000).toList()
                val search = LogicT.fromList(Logic.monad, expected)
                search.observeAll() shouldBe expected
                search.observeMany(expected.size) shouldBe expected
            }

            it("should skip 99,999 empty branches before the first result") {
                val source = LogicT.fromList(Logic.monad, (0 until 100_000).toList())
                val search = source bind { n -> if (n == 99_999) Logic.pure(n) else Logic.empty() }

                search.observe() shouldBe Maybe.Just(99_999)
            }

            it("should exhaust 100,000 empty branches") {
                val source = LogicT.fromList(Logic.monad, (0 until 100_000).toList())
                val search = source bind { Logic.empty<Int>() }

                search.observe() shouldBe Maybe.None()
                search.observeAll() shouldBe emptyList<Int>()
            }

            it("should resume after empty branches in depth-first order and stop at the limit") {
                val source = LogicT.fromList(Logic.monad, (0..100_001).toList())
                val search = source bind { n ->
                    when (n) {
                        0, 100_000 -> Logic.of(n, n + 1)
                        100_001 -> error("Evaluated a candidate beyond the limit")
                        else -> Logic.defer { Logic.empty() }
                    }
                }

                search.observeMany(4) shouldBe listOf(0, 1, 100_000, 100_001)
            }

            it("should leave deferred branches beyond the limit unevaluated") {
                var runs = 0
                val deferred = Logic.defer {
                    runs += 1
                    Logic.pure(3)
                }
                val search = Logic.of(1, 2) orElse deferred
                deferred.observeMany(0) shouldBe emptyList<Int>()
                deferred.observeMany(-1) shouldBe emptyList<Int>()
                search.observeMany(2) shouldBe listOf(1, 2)
                runs shouldBe 0
                search.observeMany(4) shouldBe listOf(1, 2, 3)
                runs shouldBe 1
            }
        }

        context("join") {
            it("should flatten nested searches with the identity base monad") {
                val nested = Logic.of<K1<K1<LogicT.T, Identity.T>, Int>>(
                    Logic.of(1, 2), Logic.empty<Int>(), Logic.pure(3)
                )
                LogicT.join(Logic.monad, nested).observeAll() shouldBe listOf(1, 2, 3)
            }
        }

        context("fairness") {
            it("should interleave infinite searches") {
                (repeatOf(1) orElse repeatOf(2)).observeMany(4) shouldBe listOf(1, 1, 1, 1)
                (repeatOf(1) interleave repeatOf(2)).observeMany(4) shouldBe listOf(1, 2, 1, 2)
            }

            it("should fairly skip 99,999 empty branches before the first result") {
                val source = LogicT.fromList(Logic.monad, (0 until 100_000).toList())
                val search = source fairBind { n -> if (n == 99_999) Logic.pure(n) else Logic.empty() }

                search.observe() shouldBe Maybe.Just(99_999)
            }

            it("should exhaust 100,000 empty branches with fairBind") {
                val source = LogicT.fromList(Logic.monad, (0 until 100_000).toList())
                val search = source fairBind { Logic.empty<Int>() }

                search.observe() shouldBe Maybe.None()
            }

            it("should resume in fair order after empty branches and stop at the limit") {
                val source = LogicT.fromList(Logic.monad, (0..100_001).toList())
                val search = source fairBind { n ->
                    when (n) {
                        0, 100_000 -> Logic.of(n, n + 1)
                        100_001 -> error("Evaluated a candidate beyond the limit")
                        else -> Logic.defer { Logic.empty() }
                    }
                }

                search.observeMany(3) shouldBe listOf(0, 100_000, 1)
            }

            it("should fairly bind into infinite searches") {
                val shifted = { x: Int -> nats(x * 100) }
                (Logic.of(0, 1) fairBind shifted).observeMany(4) shouldBe listOf(0, 100, 1, 101)
                (Logic.of(0, 1) bind shifted).observeMany(4) shouldBe listOf(0, 1, 2, 3)
            }
        }

        context("pruning") {
            it("should branch with ifte") {
                Logic.of(1, 2).ifte({ Logic.pure(it * 10) }, Logic.pure(0)).observeAll() shouldBe listOf(10, 20)
                Logic.empty<Int>().ifte({ Logic.pure(it * 10) }, Logic.pure(0)).observeAll() shouldBe listOf(0)
            }

            it("should keep the first result with once, even of an infinite search") {
                nats(7).once().observeAll() shouldBe listOf(7)
            }

            it("should negate with lnot") {
                Logic.empty<Int>().lnot().observeAll() shouldBe listOf(Unit)
                nats(0).lnot().observeAll() shouldBe listOf()
            }
        }

        context("fx") {
            it("should enumerate combinations with replay") {
                val triples = Logic.fx {
                    val a = Logic.of(1, 2, 3, 4, 5).bind()
                    val b = Logic.of(1, 2, 3, 4, 5).bind()
                    val c = Logic.of(1, 2, 3, 4, 5).bind()
                    if (a <= b && a * a + b * b == c * c) Logic.pure(Unit).bind() else Logic.empty<Unit>().bind()
                    Triple(a, b, c)
                }
                triples.observeAll() shouldBe listOf(Triple(3, 4, 5))
            }
        }

        context("over IO") {
            it("should defer effects until observed and stop early") {
                val io = object : IOMonadIO {}
                var runs = 0
                val tick = LogicT.liftIO(io, IO { runs += 1; runs })
                val search = tick orElse tick orElse tick
                runs shouldBe 0
                IO.narrow(search.observeManyT(2)).unsafeRun() shouldBe listOf(1, 2)
                runs shouldBe 2
            }
        }
    }
})
