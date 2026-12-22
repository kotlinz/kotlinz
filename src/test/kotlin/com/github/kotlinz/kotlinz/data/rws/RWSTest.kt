package com.github.kotlinz.kotlinz.data.rws

import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class RWSTest : DescribeSpec({
    describe("RWS") {
        val type = StringMonoid::class.java
        val monad = object : RWSMonad<Int, StringMonoid, Int> { override val type = type }
        val f = { x: Int -> RWS<Int, StringMonoid, Int, Int>(type) { r, s -> Triple(x + r, s * 2, StringMonoid("f")) } }
        val g = { x: Int -> RWS<Int, StringMonoid, Int, Int>(type) { r, s -> Triple(x * r, s + 1, StringMonoid("g")) } }
        val m = RWS<Int, StringMonoid, Int, Int>(type) { r, s -> Triple(r + s, s, StringMonoid("m")) }

        context("fmap") {
            val reverse = MonoidOf(StringMonoid("")) { a, b -> StringMonoid(b.value + a.value) }
            val reverseFunctor = object : RWSFunctorWithMonoid<Int, StringMonoid, Int> {
                override val logMonoid = reverse
            }
            val next = RWS.tell<Int, StringMonoid, Int>(type, StringMonoid("b"))

            it("preserves the source dictionary for subsequent binds") {
                val source = RWS.tell<Int, StringMonoid, Int>(reverse, StringMonoid("a"))
                listOf(source fmap { it }, monad.fmap({ it }, source)).forEach { mapped ->
                    (mapped bind { next }).run(2, 10) shouldBe Triple(Unit, 10, StringMonoid("ba"))
                    mapped.logMonoid shouldBe reverse
                    shouldThrow<IllegalStateException> { mapped.type }
                }
            }

            it("preserves the source class and combination order") {
                val source = RWS.tell<Int, StringMonoid, Int>(type, StringMonoid("a"))
                listOf(source fmap { it }, reverseFunctor.fmap({ it }, source)).forEach { mapped ->
                    (mapped bind { next }).run(2, 10) shouldBe Triple(Unit, 10, StringMonoid("ab"))
                    mapped.type shouldBe type
                }
            }
        }

        context("as Monad") {
            it("should satisfy left identity") {
                monad.bind(f, monad.pure(1)).run(3, 5) shouldBe f(1).run(3, 5)
            }

            it("should satisfy right identity") {
                monad.bind({ monad.pure(it) }, m).run(3, 5) shouldBe m.run(3, 5)
            }

            it("should satisfy associativity") {
                val left = monad.bind(g, monad.bind(f, m))
                val right = monad.bind({ x: Int -> monad.bind(g, f(x)) }, m)
                left.run(3, 5) shouldBe right.run(3, 5)
            }
        }

        context("applicative lifting") {
            val logMonoid = MonoidOf<List<String>>(emptyList()) { a, b -> a + b }

            fun step(name: String) = RWS<Int, List<String>, Int, Int>(logMonoid) { environment, state ->
                Triple(state, state + environment, listOf(name))
            }

            it("should map the result and preserve the state and log with liftA") {
                val lift = RWS.liftA<Int, List<String>, Int, Int, String>(logMonoid) { "value=$it" }

                lift(step("first")).run(2, 10) shouldBe Triple("value=10", 12, listOf("first"))
            }

            it("should thread state and combine logs left to right with liftA2") {
                val lift = RWS.liftA2<Int, List<String>, Int, Int, Int, String>(logMonoid) { a, b -> "$a,$b" }

                lift(step("first"), step("second")).run(2, 10) shouldBe
                    Triple("10,12", 14, listOf("first", "second"))
            }

            it("should thread state and combine logs left to right with liftA3") {
                val lift = RWS.liftA3<Int, List<String>, Int, Int, Int, Int, String>(logMonoid) { a, b, c -> "$a,$b,$c" }

                lift(step("first"), step("second"), step("third")).run(2, 10) shouldBe
                    Triple("10,12,14", 16, listOf("first", "second", "third"))
            }
        }

        context("with a log dictionary") {
            val logMonoid = MonoidOf<List<String>>(emptyList()) { a, b -> a + b }

            it("sequences logs in order while reading the environment and threading state") {
                val first = RWS<Int, List<String>, Int, Int>(logMonoid) { r, s ->
                    Triple(r, s + r, listOf("environment=$r"))
                }
                val program = first.local { it * 2 } bind { r ->
                    RWS.state<Int, List<String>, Int, Int>(logMonoid) { s -> Pair(s, s + r) } bind { s ->
                        RWS.writer(logMonoid, Pair(s, listOf("state=$s")))
                    }
                }

                program.run(2, 10) shouldBe Triple(14, 18, listOf("environment=4", "state=14"))
            }

            it("uses the dictionary for a monad comprehension") {
                val program = RWS.fx<Int, List<String>, Int, Int>(logMonoid) {
                    val r = RWS.ask<Int, List<String>, Int>(logMonoid).bind()
                    RWS.tell<Int, List<String>, Int>(logMonoid, listOf("environment=$r")).bind()
                    RWS.modify<Int, List<String>, Int>(logMonoid) { it + r }.bind()
                    val s = RWS.get<Int, List<String>, Int>(logMonoid).bind()
                    RWS.tell<Int, List<String>, Int>(logMonoid, listOf("state=$s")).bind()
                    s
                }

                program.run(2, 10) shouldBe Triple(12, 12, listOf("environment=2", "state=12"))
            }
        }

        context("with primitives") {
            it("should combine reader, writer and state") {
                val program = RWS.ask<Int, StringMonoid, Int>(type) bind { r ->
                    RWS.tell<Int, StringMonoid, Int>(type, StringMonoid("r=$r;")) bind {
                        RWS.modify<Int, StringMonoid, Int>(type) { it + r } bind {
                            RWS.get<Int, StringMonoid, Int>(type)
                        }
                    }
                }
                program.type shouldBe type
                program.run(2, 10) shouldBe Triple(12, 12, StringMonoid("r=2;"))
            }

            it("should run with local environment") {
                RWS.ask<Int, StringMonoid, Int>(type).local { it * 10 }.eval(2, 0).first shouldBe 20
            }

            it("should replace state with put") {
                RWS.put<Int, StringMonoid, Int>(type, 7).exec(0, 1) shouldBe Pair(7, StringMonoid(""))
            }
        }
    }
})
