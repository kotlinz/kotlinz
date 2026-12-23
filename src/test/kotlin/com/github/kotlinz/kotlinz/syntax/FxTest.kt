package com.github.kotlinz.kotlinz.syntax

import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.data.eval.Eval
import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.monoid.toListMonoid
import com.github.kotlinz.kotlinz.data.reader.Reader
import com.github.kotlinz.kotlinz.data.reader.ask
import com.github.kotlinz.kotlinz.data.rws.RWS
import com.github.kotlinz.kotlinz.data.state.State
import com.github.kotlinz.kotlinz.data.state.get
import com.github.kotlinz.kotlinz.data.state.put
import com.github.kotlinz.kotlinz.data.trying.Try
import com.github.kotlinz.kotlinz.data.writer.Writer
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf

class FxTest : DescribeSpec({
    describe("fx") {
        it("should bind Identity values") {
            Identity.fx { Identity(1).bind() + Identity(2).bind() } shouldBe Identity(3)
        }

        it("should bind Just values") {
            Maybe.fx { Maybe.Just(1).bind() + Maybe.Just(2).bind() } shouldBe Maybe.Just(3)
        }

        it("should preserve Just(null) as a successful result") {
            Maybe.fx { Maybe.Just<Int?>(null).bind() } shouldBe Maybe.Just<Int?>(null)
        }

        it("should short-circuit on None and run cleanup exactly once") {
            var reached = false
            var cleanups = 0
            val result = Maybe.fx {
                val a = Maybe.Just(1).bind()
                try {
                    val b = Maybe.None<Int>().bind()
                    reached = true
                    a + b
                } finally {
                    cleanups += 1
                }
            }
            result shouldBe Maybe.None<Int>()
            reached shouldBe false
            cleanups shouldBe 1
        }

        it("should return None even if the block catches the short-circuit") {
            val result = Maybe.fx {
                try {
                    Maybe.None<Int>().bind()
                } catch (_: RuntimeException) {
                    42
                }
            }
            result shouldBe Maybe.None<Int>()
        }

        it("should propagate an exception raised during Maybe cleanup") {
            val failure = IllegalStateException("cleanup failed")
            val thrown = shouldThrow<IllegalStateException> {
                Maybe.fx {
                    try {
                        Maybe.None<Int>().bind()
                    } finally {
                        throw failure
                    }
                }
            }
            (thrown === failure) shouldBe true
        }

        it("should bind Right values") {
            Either.fx<String, Int> {
                Either.Right<String, Int>(1).bind() + Either.Right<String, Int>(2).bind()
            } shouldBe Either.Right<String, Int>(3)
        }

        it("should preserve Right(null) as a successful result") {
            Either.fx<String, Int?> {
                Either.Right<String, Int?>(null).bind()
            } shouldBe Either.Right<String, Int?>(null)
        }

        it("should short-circuit on Left and run cleanup exactly once") {
            var reached = false
            var cleanups = 0
            val result = Either.fx<String, Int> {
                val a = Either.Right<String, Int>(1).bind()
                try {
                    val b = Either.Left<String, Int>("error").bind()
                    reached = true
                    a + b
                } finally {
                    cleanups += 1
                }
            }
            result shouldBe Either.Left<String, Int>("error")
            reached shouldBe false
            cleanups shouldBe 1
        }

        it("should return the original Left even if the block catches the short-circuit") {
            val result = Either.fx<String, Int> {
                try {
                    Either.Left<String, Int>("error").bind()
                } catch (_: RuntimeException) {
                    42
                }
            }
            result shouldBe Either.Left<String, Int>("error")
        }

        it("should preserve the first Left when cleanup binds another Left") {
            val result = Either.fx<String?, Int> {
                try {
                    Either.Left<String?, Int>(null).bind()
                } finally {
                    Either.Left<String?, Unit>("cleanup failed").bind()
                }
            }
            result shouldBe Either.Left<String?, Int>(null)
        }

        it("should propagate an exception raised during Either cleanup") {
            val failure = IllegalStateException("cleanup failed")
            val thrown = shouldThrow<IllegalStateException> {
                Either.fx<String, Int> {
                    try {
                        Either.Left<String, Int>("error").bind()
                    } finally {
                        throw failure
                    }
                }
            }
            (thrown === failure) shouldBe true
        }

        it("should let an outer signal escape a nested scope that has already failed") {
            var continued = false
            val result = Either.fx<String, Int> {
                try {
                    Either.Left<String, Int>("outer").bind()
                } catch (outer: RuntimeException) {
                    Maybe.fx {
                        try {
                            Maybe.None<Int>().bind()
                        } finally {
                            throw outer
                        }
                    }
                    continued = true
                    42
                }
            }
            result shouldBe Either.Left<String, Int>("outer")
            continued shouldBe false
        }

        it("should propagate unrelated exceptions from Maybe and Either blocks") {
            val failure = IllegalArgumentException("invalid input")
            val fromMaybe = shouldThrow<IllegalArgumentException> { Maybe.fx<Int> { throw failure } }
            val fromEither = shouldThrow<IllegalArgumentException> { Either.fx<String, Int> { throw failure } }
            (fromMaybe === failure) shouldBe true
            (fromEither === failure) shouldBe true
        }

        it("should turn exceptions into Failure") {
            Try.fx<Int> { 1 / Try.pure(0).bind() }.shouldBeInstanceOf<Try.Failure<Int>>()
        }

        it("should bind Eval values lazily") {
            var evaluated = false
            val result = Eval.fx { Eval.later { evaluated = true; 1 }.bind() + 1 }
            evaluated shouldBe false
            result.value shouldBe 2
        }

        it("should recover from a failed Eval bind and memoize the result") {
            var attempts = 0
            val result = Eval.fx {
                try {
                    Eval.later<Int> {
                        attempts += 1
                        error("boom")
                    }.bind()
                } catch (_: IllegalStateException) {
                    Eval.now(42).bind()
                }
            }

            attempts shouldBe 0
            result.value shouldBe 42
            result.value shouldBe 42
            attempts shouldBe 1
        }

        it("should run finally before propagating an uncaught Eval bind failure") {
            var cleanups = 0
            val failure = IllegalStateException("boom")
            val result = Eval.fx {
                try {
                    Eval.later<Int> { throw failure }.bind()
                } finally {
                    cleanups += 1
                }
            }

            val thrown = shouldThrow<IllegalStateException> { result.value }
            (thrown === failure) shouldBe true
            cleanups shouldBe 1
        }

        it("should defer IO effects and allow running repeatedly") {
            var count = 0
            val io = IO.fx { IO { count += 1; count }.bind() * 10 }
            count shouldBe 0
            io.unsafeRun() shouldBe 10
            io.unsafeRun() shouldBe 20
        }

        it("should recover from a failed IO bind and run finally once per execution") {
            var attempts = 0
            var cleanups = 0
            val failure = IllegalStateException("boom")
            val io = IO.fx {
                try {
                    IO<Int> {
                        attempts += 1
                        throw failure
                    }.bind()
                } catch (caught: IllegalStateException) {
                    (caught === failure) shouldBe true
                    IO.pure(42).bind()
                } finally {
                    cleanups += 1
                }
            }

            attempts shouldBe 0
            cleanups shouldBe 0
            io.unsafeRun() shouldBe 42
            attempts shouldBe 1
            cleanups shouldBe 1
            io.unsafeRun() shouldBe 42
            attempts shouldBe 2
            cleanups shouldBe 2
        }

        it("should run finally before propagating an uncaught IO bind failure") {
            var cleanups = 0
            val failure = IllegalStateException("boom")
            val io = IO.fx {
                try {
                    IO.raiseError<Int>(failure).bind()
                } finally {
                    cleanups += 1
                }
            }

            val thrown = shouldThrow<IllegalStateException> { io.unsafeRun() }
            (thrown === failure) shouldBe true
            cleanups shouldBe 1
        }

        it("should read the environment") {
            Reader.fx<Int, Int> { ask<Int>().bind() * 2 }.run(21) shouldBe 42
        }

        it("should accumulate Writer output") {
            val result = Writer.fx(ListMonoid::class.java) {
                val a = Writer(ListMonoid::class.java, Pair(1, listOf("a").toListMonoid())).bind()
                val b = Writer(ListMonoid::class.java, Pair(2, listOf("b").toListMonoid())).bind()
                a + b
            }
            result.run shouldBe Pair(3, listOf("a", "b").toListMonoid())
        }

        it("should thread State and allow running repeatedly") {
            val counter = State.fx<Int, Int> {
                val n = get<Int>().bind()
                put(n + 1).bind()
                n * 10
            }
            counter.run(1) shouldBe Pair(10, 2)
            counter.run(5) shouldBe Pair(50, 6)
        }

        it("should recover from a failed State bind with the last successful state") {
            val program = State.fx<Int, Int> {
                put(get<Int>().bind() + 1).bind()
                try {
                    State<Int, Int> { error("boom") }.bind()
                } catch (_: IllegalStateException) {
                    val state = get<Int>().bind()
                    put(state * 2).bind()
                    state
                }
            }

            program.run(1) shouldBe Pair(2, 4)
            program.run(5) shouldBe Pair(6, 12)
        }

        it("should run finally before propagating an uncaught State bind failure") {
            var cleanups = 0
            val failure = IllegalStateException("boom")
            val program = State.fx<Unit, Int> {
                try {
                    State<Unit, Int> { throw failure }.bind()
                } finally {
                    cleanups += 1
                }
            }

            val thrown = shouldThrow<IllegalStateException> { program.run(Unit) }
            (thrown === failure) shouldBe true
            cleanups shouldBe 1
        }

        it("should combine reader, writer and state in RWS") {
            val type = ListMonoid::class.java
            val program = RWS.fx<Int, ListMonoid, Int, Int>(type) {
                val r = RWS.ask<Int, ListMonoid, Int>(type).bind()
                val s = RWS.get<Int, ListMonoid, Int>(type).bind()
                RWS.tell<Int, ListMonoid, Int>(type, listOf(r + s).toListMonoid()).bind()
                RWS.put<Int, ListMonoid, Int>(type, s * 2).bind()
                r + s
            }
            program.run(1, 2) shouldBe Triple(3, 4, listOf(3).toListMonoid())
        }
    }
})
