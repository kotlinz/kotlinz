package com.github.kotlinz.kotlinz.data.gen

import com.github.kotlinz.kotlinz.data.JavaGenElements
import com.github.kotlinz.kotlinz.data.state.State
import com.github.kotlinz.kotlinz.law.ObservedMonadLaw
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe

class GenTest : DescribeSpec({
    describe("Gen") {
        val seeds = (0L..20L).toList()
        fun <A> samples(gen: Gen<A>): List<A> = (0L until 500L).map { gen.sample(it) }

        context("as Monad") {
            val law = ObservedMonadLaw(object : GenMonad {}) { g -> seeds.map { Gen.narrow(g).run(Seed(it)) } }
            val f = { x: Int -> Gen.choose(minOf(0, x), maxOf(0, x)) }
            val g = { x: Int -> Gen.boolean() fmap { if (it) x else -x } }

            it("should satisfy laws") { law.assertSatisfyingMonadLaw(3, Gen.int(), f, g) }
            it("should satisfy laws with pure") { law.assertSatisfyingMonadLaw(3, Gen.pure(3), f, g) }
        }

        context("determinism") {
            it("should produce the same value and seed for the same seed") {
                val gen = Gen.listOf(5, Gen.int())
                gen.run(Seed(42L)) shouldBe gen.run(Seed(42L))
            }

            it("should produce different values for different seeds") {
                Gen.long().sample(1L) shouldNotBe Gen.long().sample(2L)
            }

            it("should match the SplitMix64 reference sequence of SplittableRandom") {
                val reference = java.util.SplittableRandom(1234567L)
                Gen.listOf(5, Gen.long()).sample(1234567L) shouldBe List(5) { reference.nextLong() }
            }

            it("should advance the seed through bind") {
                Gen.listOf(10, Gen.long()).sample(7L).toSet().size shouldBe 10
            }
        }

        context("primitives") {
            it("should reject reversed bounds and empty ranges at construction") {
                shouldThrow<IllegalArgumentException> { Gen.choose(2, 0) }
                shouldThrow<IllegalArgumentException> { Gen.int(1..0) }
            }

            it("should keep choose within its inclusive bounds") {
                val values = samples(Gen.choose(-2, 3))
                values.all { it in -2..3 } shouldBe true
                values.toSet() shouldBe (-2..3).toSet()
            }

            it("should cover the full Int range edges without overflow") {
                samples(Gen.choose(Int.MIN_VALUE, Int.MAX_VALUE)).toSet().size shouldBe 500
                samples(Gen.int(5..5)).toSet() shouldBe setOf(5)
            }

            it("should generate both booleans and doubles in [0, 1)") {
                samples(Gen.boolean()).toSet() shouldBe setOf(true, false)
                samples(Gen.double()).all { it >= 0.0 && it < 1.0 } shouldBe true
            }
        }

        context("combinators") {
            it("should reject empty choices at construction") {
                shouldThrow<IllegalArgumentException> { Gen.elements<Int>() }
                shouldThrow<IllegalArgumentException> { Gen.oneOf<Int>() }
            }

            it("should pick elements and generators") {
                samples(Gen.elements("a", "b", "c")).toSet() shouldBe setOf("a", "b", "c")
                samples(Gen.oneOf(Gen.pure(1), Gen.choose(10, 11))).toSet() shouldContainAll setOf(1, 10, 11)
            }

            it("should match the index and next seed from choose for three candidates") {
                val index = Gen.choose(0, 2)
                val element = Gen.elements(0, 1, 2)
                val generator = Gen.oneOf(Gen.pure(0), Gen.pure(1), Gen.pure(2))

                seeds.map(::Seed).forEach { seed ->
                    val expected = index.run(seed)
                    element.run(seed) shouldBe expected
                    generator.run(seed) shouldBe expected
                }
            }

            it("should reproduce the documented oneOf sample") {
                Gen.listOf(3, Gen.oneOf(Gen.pure("a"), Gen.pure("b"))).sample(1L) shouldBe listOf("b", "b", "a")
            }

            it("should preserve same-seed samples when Java mutates the candidate array") {
                JavaGenElements.sampleBeforeAndAfterArrayMutation() shouldBe listOf("before", "before")
            }

            it("should generate lists of a fixed or generated size") {
                Gen.listOf(4, Gen.int()).sample(3L).size shouldBe 4
                samples(Gen.listOf(Gen.choose(0, 3), Gen.int())).map { it.size }.toSet() shouldBe setOf(0, 1, 2, 3)
            }

            it("should match the values and final seed of sequential generator calls") {
                val element = Gen.long()
                val list = Gen.listOf(3, element)
                listOf(42L, -7L).forEach { rawSeed ->
                    val seed = Seed(rawSeed)
                    val (first, secondSeed) = element.run(seed)
                    val (second, thirdSeed) = element.run(secondSeed)
                    val (third, finalSeed) = element.run(thirdSeed)

                    list.run(seed) shouldBe Pair(listOf(first, second, third), finalSeed)
                }
            }

            it("should return an empty list and preserve the seed for non-positive fixed sizes") {
                val element = Gen<Int>(State { error("Element generator must not run") })
                val seed = Seed(42L)

                Gen.listOf(0, element).run(seed) shouldBe Pair(emptyList<Int>(), seed)
                Gen.listOf(-1, element).run(seed) shouldBe Pair(emptyList<Int>(), seed)
            }

            it("should return an empty list and keep the size generator's seed for non-positive generated sizes") {
                val element = Gen<Int>(State { error("Element generator must not run") })
                val seed = Seed(42L)
                val nextSeed = seed.next().second

                listOf(0, -1).forEach { size ->
                    val sizeGen = Gen.long() fmap { size }
                    Gen.listOf(sizeGen, element).run(seed) shouldBe Pair(emptyList<Int>(), nextSeed)
                }
            }
        }

        context("fx") {
            it("should start a fresh block and thread the seed through binds on every run") {
                var runs = 0
                val gen = Gen.fx {
                    runs += 1
                    listOf(Gen.long().bind(), Gen.long().bind())
                }
                val seed = Seed(9L)
                val expected = Gen.listOf(2, Gen.long()).run(seed)

                runs shouldBe 0
                gen.run(seed) shouldBe expected
                runs shouldBe 1
                gen.sample(seed.value) shouldBe expected.first
                runs shouldBe 2
                gen.sample(seed.value) shouldBe expected.first
                runs shouldBe 3
            }

            it("should resume from the last successful seed after a failed bind on every run") {
                val gen = Gen.fx {
                    val first = Gen.long().bind()
                    val second = try {
                        Gen.long().fmap<Long> { error("boom") }.bind()
                    } catch (_: IllegalStateException) {
                        Gen.long().bind()
                    }
                    listOf(first, second)
                }
                val seed = Seed(42L)
                val (first, next) = seed.next()
                val (second, finalSeed) = next.next()

                repeat(2) { gen.run(seed) shouldBe Pair(listOf(first, second), finalSeed) }
            }

            it("should catch generator exceptions at bind and run the finalizer") {
                var finalized = false
                val gen = Gen.fx {
                    try {
                        Gen.pure(1).fmap<Int> { error("boom") }.bind()
                    } catch (_: IllegalStateException) {
                        42
                    } finally {
                        finalized = true
                    }
                }

                gen.sample(0L) shouldBe 42
                finalized shouldBe true
            }

            it("should run the finalizer before propagating an uncaught generator exception") {
                var finalized = false
                val failure = IllegalStateException("boom")
                val failing = Gen<Int>(State { throw failure })
                val gen = Gen.fx {
                    try {
                        failing.bind()
                    } finally {
                        finalized = true
                    }
                }

                shouldThrow<IllegalStateException> { gen.sample(0L) } shouldBe failure
                finalized shouldBe true
            }
        }
    }
})
