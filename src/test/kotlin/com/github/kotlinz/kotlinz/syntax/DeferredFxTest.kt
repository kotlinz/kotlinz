package com.github.kotlinz.kotlinz.syntax

import com.github.kotlinz.kotlinz.data.function.Function0
import com.github.kotlinz.kotlinz.data.function.Function1
import com.github.kotlinz.kotlinz.data.indexedstate.IndexedState
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.toListMonoid
import com.github.kotlinz.kotlinz.data.reader.Reader
import com.github.kotlinz.kotlinz.data.rws.RWS
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class DeferredFxTest : DescribeSpec({
    describe("Function0.fx") {
        it("should recover from a failed bind on each run") {
            var evaluations = 0
            val program = Function0.fx {
                try {
                    Function0<Int> { error("boom") }.bind()
                } catch (_: IllegalStateException) {
                    Function0 { ++evaluations }.bind()
                }
            }

            evaluations shouldBe 0
            program() shouldBe 1
            program() shouldBe 2
        }

        it("should run finally before propagating an uncaught bind failure") {
            assertBindUnwinds { failure, cleanup ->
                val program = Function0.fx {
                    try {
                        Function0<Int> { throw failure }.bind()
                    } finally {
                        cleanup()
                    }
                }
                program()
            }
        }
    }

    describe("Function1.fx") {
        it("should recover from a failed bind on each run") {
            var evaluations = 0
            val program = Function1.fx<Int, Int> {
                val input = Function1 { input: Int -> input }.bind()
                try {
                    Function1<Int, Int> { error("boom") }.bind()
                } catch (_: IllegalStateException) {
                    input + Function1 { input: Int -> input + ++evaluations }.bind()
                }
            }

            evaluations shouldBe 0
            program(10) shouldBe 21
            program(20) shouldBe 42
        }

        it("should run finally before propagating an uncaught bind failure") {
            assertBindUnwinds { failure, cleanup ->
                val program = Function1.fx<Int, Int> {
                    try {
                        Function1<Int, Int> { throw failure }.bind()
                    } finally {
                        cleanup()
                    }
                }
                program(10)
            }
        }
    }

    describe("Reader.fx") {
        it("should recover from a failed bind and run finally on each run") {
            var evaluations = 0
            var cleanups = 0
            val program = Reader.fx<Int, Int> {
                val input = Reader.ask<Int>().bind()
                try {
                    Reader<Int, Int> { error("boom") }.bind()
                } catch (_: IllegalStateException) {
                    input + Reader<Int, Int> { it + ++evaluations }.bind()
                } finally {
                    cleanups += 1
                }
            }

            evaluations shouldBe 0
            cleanups shouldBe 0
            program.run(10) shouldBe 21
            cleanups shouldBe 1
            program.run(20) shouldBe 42
            cleanups shouldBe 2
        }

        it("should run finally before propagating an uncaught bind failure") {
            assertBindUnwinds { failure, cleanup ->
                val program = Reader.fx<Int, Int> {
                    try {
                        Reader<Int, Int> { throw failure }.bind()
                    } finally {
                        cleanup()
                    }
                }
                program.run(10)
            }
        }
    }

    describe("IndexedState.fx") {
        it("should recover from a failed bind on each run") {
            var evaluations = 0
            val program = IndexedState.fx<Int, Int> {
                IndexedState.modify<Int, Int> { it + ++evaluations }.bind()
                try {
                    IndexedState<Int, Int, Int> { error("boom") }.bind()
                } catch (_: IllegalStateException) {
                    IndexedState.get<Int>().bind()
                }
            }

            evaluations shouldBe 0
            program.run(10) shouldBe Pair(11, 11)
            program.run(20) shouldBe Pair(22, 22)
        }

        it("should run finally before propagating an uncaught bind failure") {
            assertBindUnwinds { failure, cleanup ->
                val program = IndexedState.fx<Int, Int> {
                    try {
                        IndexedState<Int, Int, Int> { throw failure }.bind()
                    } finally {
                        cleanup()
                    }
                }
                program.run(10)
            }
        }
    }

    describe("RWS.fx") {
        val type = ListMonoid::class.java

        it("should recover from a failed bind on each run") {
            var evaluations = 0
            val program = RWS.fx<Int, ListMonoid, Int, Int>(type) {
                RWS<Int, ListMonoid, Int, Unit>(type) { r, s -> Triple(Unit, s + ++evaluations, listOf(r).toListMonoid()) }.bind()
                try {
                    RWS<Int, ListMonoid, Int, Int>(type) { _, _ -> error("boom") }.bind()
                } catch (_: IllegalStateException) {
                    RWS<Int, ListMonoid, Int, Int>(type) { r, s -> Triple(s, s + r, listOf(s).toListMonoid()) }.bind()
                }
            }

            evaluations shouldBe 0
            program.run(2, 10) shouldBe Triple(11, 13, listOf(2, 11).toListMonoid())
            program.run(4, 20) shouldBe Triple(22, 26, listOf(4, 22).toListMonoid())
        }

        it("should run finally before propagating an uncaught bind failure") {
            assertBindUnwinds { failure, cleanup ->
                val program = RWS.fx<Int, ListMonoid, Int, Int>(type) {
                    try {
                        RWS<Int, ListMonoid, Int, Int>(type) { _, _ -> throw failure }.bind()
                    } finally {
                        cleanup()
                    }
                }
                program.run(2, 10)
            }
        }
    }
})

private fun assertBindUnwinds(run: (IllegalStateException, () -> Unit) -> Unit) {
    val failure = IllegalStateException("boom")
    var cleanups = 0
    val thrown = shouldThrow<IllegalStateException> { run(failure) { cleanups += 1 } }
    (thrown === failure) shouldBe true
    cleanups shouldBe 1
}
