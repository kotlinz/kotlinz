package com.github.kotlinz.kotlinz.data.function

import com.github.kotlinz.kotlinz.K3
import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.law.ApplicativeLaw
import com.github.kotlinz.kotlinz.data.listk.ListKTraversable
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.law.ChoiceLaw
import com.github.kotlinz.kotlinz.law.ClosedLaw
import com.github.kotlinz.kotlinz.law.CochoiceLaw
import com.github.kotlinz.kotlinz.law.FunctorLaw
import com.github.kotlinz.kotlinz.law.ProfunctorLaw
import com.github.kotlinz.kotlinz.law.StrongLaw
import com.github.kotlinz.kotlinz.law.TraversingLaw
import com.github.kotlinz.kotlinz.law.listWander
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

private val inputs = listOf(-2, 0, 1, 5)

@Suppress("UNCHECKED_CAST")
private fun function1Eq(a: Any?, b: Any?): Boolean =
    inputs.all { (a as Function1<Int, *>).run(it) == (b as Function1<Int, *>).run(it) }

class Function1Test : DescribeSpec({
    describe("Function1") {
        val monad = object : Function1Monad<Int> {}
        val arrow = object : Function1Arrow {}
        val m = Function1 { r: Int -> r + 3 }
        val f = { x: Int -> Function1 { r: Int -> x * r } }
        val g = { x: Int -> Function1 { r: Int -> x - r } }

        context("as Functor") {
            it("should satisfy laws") { FunctorLaw(monad, ::function1Eq).assertSatisfyingFunctorLaw(m, { it + 1 }, { it * 2 }) }
        }

        context("as Applicative") {
            val u = Function1 { r: Int -> { s: String -> s.length + r } }
            val v = Function1 { r: Int -> { i: Int -> (i * r).toString() } }

            it("should satisfy laws") { ApplicativeLaw(monad, ::function1Eq).assertSatisfyingApplicativeLaw(m, 1, u, v) { it.toString() } }
        }

        context("applicative lifting") {
            it("should transform the wrapped function's output with liftA") {
                val lifted = Function1.liftA<Int, Int, String> { "result=$it" }(m)

                lifted(2) shouldBe "result=5"
                lifted(-4) shouldBe "result=-1"
            }

            it("should combine two functions of the same input with liftA2") {
                val doubled = Function1 { input: Int -> input * 2 }
                val lifted = Function1.liftA2<Int, Int, Int, Int>(Int::minus)(m, doubled)

                lifted(2) shouldBe 1
                lifted(5) shouldBe -2
            }

            it("should defer all three functions and combine their results in argument order with liftA3") {
                val calls = mutableListOf<Pair<String, Int>>()
                fun part(name: String) = Function1 { input: Int ->
                    calls += name to input
                    "$name$input"
                }

                val lifted = Function1.liftA3<Int, String, String, String, String> { a, b, c -> "$a/$b/$c" }(
                    part("a"), part("b"), part("c")
                )

                calls shouldBe emptyList()
                lifted(7) shouldBe "a7/b7/c7"
                calls shouldBe listOf("a" to 7, "b" to 7, "c" to 7)
            }

            it("should propagate an input function's exception without running later functions") {
                val failure = IllegalArgumentException("invalid input")
                val invalid = Function1<Int, Int> { throw failure }
                val unused = Function1<Int, Int> { error("Unexpected third function call") }
                val lifted = Function1.liftA3<Int, Int, Int, Int, Int> { _, _, _ -> error("Unexpected combination") }(
                    m, invalid, unused
                )

                runCatching { lifted(7) }.exceptionOrNull() shouldBe failure
            }
        }

        context("as Monad") {
            it("should satisfy left identity") { function1Eq(monad.bind(f, monad.pure(1)), f(1)) shouldBe true }
            it("should satisfy right identity") { function1Eq(monad.bind({ monad.pure(it) }, m), m) shouldBe true }

            it("should satisfy associativity") {
                function1Eq(monad.bind(g, monad.bind(f, m)), monad.bind({ x: Int -> monad.bind(g, f(x)) }, m)) shouldBe true
            }

            it("should support fx") {
                Function1.fx<Int, Int> { m.bind() * Function1 { r: Int -> r }.bind() }(2) shouldBe 10
            }
        }

        context("as Category") {
            it("should satisfy identity laws") {
                function1Eq(arrow.compose(arrow.id(), m), m) shouldBe true
                function1Eq(arrow.compose(m, arrow.id()), m) shouldBe true
            }

            it("should satisfy associativity") {
                val h = Function1 { x: Int -> x * x }
                val k = Function1 { x: Int -> x - 1 }
                function1Eq(arrow.compose(h, arrow.compose(k, m)), arrow.compose(arrow.compose(h, k), m)) shouldBe true
            }
        }

        context("as Profunctor") {
            it("should satisfy laws") { ProfunctorLaw(object : Function1Profunctor {}, ::function1Eq).assertSatisfyingProfunctorLaw(m) }
            it("should map input and output") { m.dimap({ s: String -> s.length }, { it * 2 })("abc") shouldBe 12 }
        }

        context("as Arrow") {
            val pairs = listOf(Pair(1, "a"), Pair(-4, "b"))

            it("should lift the identity function to id") { function1Eq(arrow.arr { x: Int -> x }, arrow.id<Int>()) shouldBe true }

            it("should preserve composition with arr") {
                val left = arrow.arr { x: Int -> (x + 1) * 2 }
                val right = arrow.compose(arrow.arr { x: Int -> x * 2 }, arrow.arr { x: Int -> x + 1 })
                function1Eq(left, right) shouldBe true
            }

            it("should satisfy first(arr f) == arr(first f)") {
                val left = arrow.first<Int, Int, String>(arrow.arr { x: Int -> x + 1 })
                val right = arrow.arr { p: Pair<Int, String> -> Pair(p.first + 1, p.second) }
                pairs.forEach { left(it) shouldBe right(it) }
            }

            it("should split and combine functions") {
                (m split Function1 { s: String -> s.length })(Pair(1, "abc")) shouldBe Pair(4, 3)
                (m combine Function1 { r: Int -> r * 2 })(5) shouldBe Pair(8, 10)
                (m andThen Function1 { x: Int -> x * 10 })(1) shouldBe 40
                m.second<String>()(Pair("x", 1)) shouldBe Pair("x", 4)
            }
        }

        context("as Strong") {
            val strong = object : Function1Strong {}

            it("should satisfy laws") { StrongLaw(strong, ::observeFunction1).assertSatisfyingStrongLaw(m) }
            it("should apply to one component") { strong.second<Int, Int, String>(m)(Pair("x", 1)) shouldBe Pair("x", 4) }
        }

        context("as Choice") {
            val choice = object : Function1Choice {}

            it("should satisfy laws") { ChoiceLaw(choice, ::observeFunction1).assertSatisfyingChoiceLaw(m) }

            it("should apply to one branch") {
                choice.left<Int, Int, String>(m)(Either.Left(1)) shouldBe Either.Left<Int, String>(4)
                choice.right<Int, Int, String>(m)(Either.Left("x")) shouldBe Either.Left<String, Int>("x")
            }
        }

        context("as Closed") {
            val closed = object : Function1Closed {}

            @Suppress("UNCHECKED_CAST")
            val asFunction = { out: Any? -> out as (Any?) -> Any? }

            it("should satisfy laws") { ClosedLaw(closed, ::observeFunction1, asFunction).assertSatisfyingClosedLaw(m) }
            it("should post-compose") { closed.closed<Int, Int, String>(m)({ s: String -> s.length })("ab") shouldBe 5 }
        }

        context("as Traversing") {
            val traversing = object : Function1Traversing {}

            it("should satisfy laws") { TraversingLaw(traversing, ::observeFunction1).assertSatisfyingTraversingLaw(m) }

            it("should map every focus") {
                traversing.wander(listWander<Int, Int>(), m)(listOf(1, 2)) shouldBe listOf(4, 5)
                Function1.narrow(traversing.traverse(object : ListKTraversable {}, m))(listKOf(1)) shouldBe listKOf(4)
            }
        }

        context("as Cochoice") {
            val cochoice = object : Function1Cochoice {}
            val v = Function1 { e: Either<Int, Int> ->
                when (e) {
                    is Either.Left -> if (e.value > 0) Either.Right(e.value) else Either.Left(e.value * 10)
                    is Either.Right -> if (e.value > 0) Either.Right(e.value - 1) else Either.Left<Int, Int>(e.value + 100)
                }
            }
            val w = Function1<Either<Either<Int, Int>, Int>, Either<Either<Int, Int>, Int>> { e ->
                val n = if (e is Either.Left && e.value is Either.Left) (e.value as Either.Left).value * 2 else 0
                Either.Left<Either<Int, Int>, Int>(Either.Left(n))
            }

            it("should satisfy laws") { CochoiceLaw(cochoice, ::observeFunction1).assertSatisfyingCochoiceLaw(v, w) }

            it("should feed the carried branch back until it is done") {
                val countdown = Function1 { e: Either<Int, Int> ->
                    when (e) {
                        is Either.Left -> Either.Right<String, Int>(e.value)
                        is Either.Right -> if (e.value == 0) Either.Left("done") else Either.Right(e.value - 1)
                    }
                }
                cochoice.unleft(countdown)(3) shouldBe "done"
                cochoice.unleft((object : Function1Choice {}).left<Int, Int, Int>(m))(2) shouldBe 5
            }
        }
    }
})

@Suppress("UNCHECKED_CAST")
private fun observeFunction1(v: K3<Function1.T, Unit, *, *>): (Any?) -> Any? = (v as Function1<Any?, Any?>).run
