package com.github.kotlinz.kotlinz.data.lazylist

import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeApplicative
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.law.AlignLaw
import com.github.kotlinz.kotlinz.law.AlternativeLaw
import com.github.kotlinz.kotlinz.law.ApplicativeLaw
import com.github.kotlinz.kotlinz.law.FoldableLaw
import com.github.kotlinz.kotlinz.law.FunctorLaw
import com.github.kotlinz.kotlinz.law.MonadLaw
import com.github.kotlinz.kotlinz.law.SemialignLaw
import com.github.kotlinz.kotlinz.law.TraversableLaw
import com.github.kotlinz.kotlinz.law.ZipLaw
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.util.LinkedList

class LazyListTest : DescribeSpec({
    describe("LazyList") {
        val xs = lazyListOf(1, 2, 3)
        val f = { x: Int -> lazyListOf(x, x * 10) }
        val g = { x: Int -> if (x > 5) LazyList.empty() else lazyListOf(x + 1) }

        context("as Functor") {
            it("should satisfy laws") { FunctorLaw(object : LazyListFunctor {}).assertSatisfyingFunctorLaw(xs, { it + 1 }, { it * 2 }) }
        }

        context("as Applicative") {
            val law = ApplicativeLaw(object : LazyListApplicative {})
            it("should satisfy laws") {
                law.assertSatisfyingApplicativeLaw(xs, 1, lazyListOf({ x: Int -> x + 1 }), lazyListOf({ x: Int -> x * 2 }, { x: Int -> x - 1 }), { x: Int -> x * 3 })
            }
            it("should apply each function to all values in order") {
                (lazyListOf(1, 2) ap lazyListOf({ x: Int -> x + 1 }, { x: Int -> x * 2 })) shouldBe lazyListOf(2, 3, 2, 4)
            }
            it("should stop at the first function when values are empty") {
                val calls = mutableListOf<String>()
                val functions = LazyList.defer {
                    calls.add("functions")
                    LazyList.iterate<(Int) -> Int>({ it + 1 }) { error("Unexpected function tail evaluation") }
                }
                val values = LazyList.defer {
                    calls.add("values")
                    LazyList.empty<Int>()
                }

                val result = values ap functions
                calls shouldBe emptyList<String>()
                result.isEmpty().shouldBeTrue()
                calls shouldBe listOf("functions", "values")
            }
            it("should leave values unevaluated when functions are empty") {
                val values = LazyList.defer<Int> { error("Unexpected value evaluation") }

                (values ap LazyList.empty<(Int) -> Int>()).isEmpty().shouldBeTrue()
            }
        }

        context("as Monad") {
            val law = MonadLaw(object : LazyListMonad {})
            it("should satisfy left identity") { law.leftIdentity(1, f).shouldBeTrue() }
            it("should satisfy right identity") { law.rightIdentity(xs).shouldBeTrue() }
            it("should satisfy associativity") { law.associativity(xs, f, g).shouldBeTrue() }
            it("should bind every element") { (xs bind f) shouldBe lazyListOf(1, 10, 2, 20, 3, 30) }
            it("should flatten with join") { LazyList.join(lazyListOf(xs, LazyList.empty(), xs)) shouldBe lazyListOf(1, 2, 3, 1, 2, 3) }
        }

        context("deep transformations") {
            it("should evaluate 100,000 nested defer calls lazily and only once") {
                var calls = 0
                val result = (1..100_000).fold(lazyListOf(42)) { list, _ ->
                    LazyList.defer { calls++; list }
                }

                calls shouldBe 0
                result.head() shouldBe Maybe.Just(42)
                result.head() shouldBe Maybe.Just(42)
                calls shouldBe 100_000
            }

            it("should recognize an empty list through 100,000 nested defer calls") {
                val result = (1..100_000).fold(LazyList.empty<Int>()) { list, _ -> LazyList.defer { list } }

                result.isEmpty().shouldBeTrue()
            }

            it("should evaluate 100,000 takes without forcing the source tail") {
                val source = LazyList.cons(1) { error("Unexpected tail evaluation") }
                val result = (1..100_000).fold(source) { list, _ -> list.take(1) }

                result.head() shouldBe Maybe.Just(1)
            }

            it("should evaluate 100,000 takeWhile calls without forcing the source tail") {
                val source = LazyList.cons(1) { error("Unexpected tail evaluation") }
                val result = (1..100_000).fold(source) { list, _ -> list.takeWhile { true } }

                result.head() shouldBe Maybe.Just(1)
            }

            it("should evaluate 100,000 zero drops without forcing the source tail") {
                val source = LazyList.cons(1) { error("Unexpected tail evaluation") }
                val result = (1..100_000).fold(source) { list, _ -> list.drop(0) }

                result.head() shouldBe Maybe.Just(1)
            }

            it("should skip the source when taking zero elements") {
                LazyList.defer<Int> { error("Unexpected source evaluation") }.take(0).isEmpty().shouldBeTrue()
            }

            it("should evaluate prefix predicates once in order and stop at the first rejection") {
                val calls = mutableListOf<String>()
                val prefix = xs.takeWhile {
                    calls.add("inner $it")
                    it < 2
                }
                val result = prefix.take(3).drop(0).takeWhile {
                    calls.add("outer $it")
                    true
                }

                calls shouldBe emptyList<String>()
                result.toList() shouldBe listOf(1)
                prefix.toList() shouldBe listOf(1)
                result.head() shouldBe Maybe.Just(1)
                calls shouldBe listOf("inner 1", "outer 1", "inner 2")
            }

            it("should evaluate 100,000 maps and memoize intermediate cells") {
                var calls = 0
                val prefix = lazyListOf(0) fmap { calls++; it + 1 }
                val mapped = (2..100_000).fold(prefix) { list, _ -> list fmap { calls++; it + 1 } }

                calls shouldBe 0
                mapped.head() shouldBe Maybe.Just(100_000)
                prefix.head() shouldBe Maybe.Just(1)
                mapped.toList() shouldBe listOf(100_000)
                calls shouldBe 100_000
            }

            it("should evaluate 100,000 binds without forcing the source tail") {
                var calls = 0
                var tailCalls = 0
                val source = LazyList.cons(0) { tailCalls++; lazyListOf(10) }
                val bound = (1..100_000).fold(source) { list, _ -> list bind { calls++; lazyListOf(it + 1) } }

                calls shouldBe 0
                bound.head() shouldBe Maybe.Just(100_000)
                bound.head() shouldBe Maybe.Just(100_000)
                calls shouldBe 100_000
                tailCalls shouldBe 0
                bound.toList() shouldBe listOf(100_000, 100_010)
                tailCalls shouldBe 1
            }

            it("should retry a failed mixed transformation while retaining successful cells") {
                var mapCalls = 0
                var bindCalls = 0
                val mapped = lazyListOf(0, 1, 2) fmap { mapCalls++; it + 1 }
                val bound = mapped bind {
                    bindCalls++
                    when {
                        it == 1 -> LazyList.empty()
                        bindCalls == 2 -> error("Bind failed")
                        else -> lazyListOf(it, -it)
                    }
                }
                val result = bound fmap { it * 10 }

                shouldThrow<IllegalStateException> { result.head() }.message shouldBe "Bind failed"
                mapCalls shouldBe 2
                result.toList() shouldBe listOf(20, -20, 30, -30)
                mapCalls shouldBe 3
            }
        }

        context("as Alternative") {
            it("should satisfy laws") { AlternativeLaw(object : LazyListAlternative {}).assertSatisfyingAlternativeLaw(xs, lazyListOf(4), LazyList.empty()) }
            it("should concatenate") { (xs orElse lazyListOf(4)) shouldBe lazyListOf(1, 2, 3, 4) }
            it("should consume deeply left-associated appends in order") {
                val values = 0 until 100_000
                val appended = values.fold(LazyList.empty<Int>()) { acc, n -> acc + LazyList.pure(n) }
                appended.head() shouldBe Maybe.Just(0)
                appended.toList() shouldBe values.toList()
            }
            it("should reuse empty results in deeply shared appends") {
                val empty = (0 until 100_000).fold(LazyList.empty<Int>()) { acc, _ -> acc + acc }
                (empty + LazyList.pure(1)).toList() shouldBe listOf(1)
                empty.toString() shouldBe "LazyList()"
                empty.isEmpty().shouldBeTrue()
            }
            it("should memoize the first cell of intermediate appends") {
                val prefix = LazyList.pure(1) + LazyList.pure(2)
                val appended = prefix + LazyList.pure(3)

                prefix.toString() shouldBe "LazyList(?)"
                appended.head() shouldBe Maybe.Just(1)
                prefix.toString() shouldBe "LazyList(1, ?)"
                prefix.toList() shouldBe listOf(1, 2)
                appended.toList() shouldBe listOf(1, 2, 3)
            }
            it("should defer the right operand until the left prefix is exhausted") {
                var calls = 0
                val right = LazyList.defer { calls++; LazyList.pure(4) }
                val appended = (LazyList.empty<Int>() + xs) + right
                appended.take(3).toList() shouldBe listOf(1, 2, 3)
                calls shouldBe 0
                appended.drop(3).head() shouldBe Maybe.Just(4)
                appended.toList() shouldBe listOf(1, 2, 3, 4)
                calls shouldBe 1
            }
        }

        context("as Foldable and Traversable") {
            val maybe = object : MaybeApplicative {}
            val positive = { x: Int -> if (x > 0) Maybe.Just(x) else Maybe.None<Int>() }

            it("should satisfy foldable laws") { FoldableLaw(object : LazyListFoldable {}).assertSatisfyingFoldableLaw(xs) }
            it("should satisfy traversable laws") { TraversableLaw(object : LazyListTraversable {}).assertSatisfyingTraversableLaw(xs, positive) { listKOf(it, -it) } }
            it("should fold") {
                xs.foldl("") { acc, x -> acc + x } shouldBe "123"
                xs.foldr("") { x, acc -> acc + x } shouldBe "321"
            }
            it("should traverse") {
                xs.traverse(maybe, positive) shouldBe Maybe.Just(xs)
                lazyListOf(1, -1).traverse(maybe, positive) shouldBe Maybe.None()
                LazyList.sequence(maybe, lazyListOf(Maybe.Just(1), Maybe.Just(2))) shouldBe Maybe.Just(lazyListOf(1, 2))
            }
        }

        context("as Semialign, Align and Zip") {
            val ys = lazyListOf(10)
            val zs = lazyListOf(100, 200)
            it("should satisfy semialign laws") { SemialignLaw(object : LazyListSemialign {}).assertSatisfyingSemialignLaw(xs, ys, zs, { it + 1 }, { it * 2 }) }
            it("should satisfy align laws") { AlignLaw(object : LazyListAlign {}).assertSatisfyingAlignLaw(xs) }
            it("should satisfy zip laws") { ZipLaw(object : LazyListZip {}).assertSatisfyingZipLaw(xs, ys, zs) }
            it("should zip an infinite list with a finite one") {
                (LazyList.iterate(0) { it + 1 } zip lazyListOf("a", "b")) shouldBe lazyListOf(Pair(0, "a"), Pair(1, "b"))
                LazyList.nil<Int>() shouldBe LazyList.empty()
            }
            it("should evaluate 100,000 nested zipWith calls and memoize the result") {
                val one = lazyListOf(1)
                var calls = 0
                val result = (1..100_000).fold(one) { list, _ ->
                    list.zipWith(one) { x, y -> calls++; x + y }
                }

                calls shouldBe 0
                result.head() shouldBe Maybe.Just(100_001)
                result.head() shouldBe Maybe.Just(100_001)
                calls shouldBe 100_000
            }
            it("should evaluate 100,000 nested alignWith calls and memoize the result") {
                val semialign = object : LazyListSemialign {}
                val one = lazyListOf(1)
                var calls = 0
                val result = (1..100_000).fold(one) { list, _ ->
                    semialign.alignWith({ calls++; it.bifoldLeft(0, Int::plus, Int::plus) }, list, one)
                }

                calls shouldBe 0
                result.head() shouldBe Maybe.Just(100_001)
                result.head() shouldBe Maybe.Just(100_001)
                calls shouldBe 100_000
            }
            it("should skip the right operand of zipWith when the left is empty") {
                val right = LazyList.defer<Int> { error("Unexpected evaluation") }
                LazyList.empty<Int>().zipWith(right, Int::plus).isEmpty().shouldBeTrue()
            }
        }

        context("fromList") {
            it("should expose only the head of a large list when requested") {
                val list = LazyList.fromList(List(1_000_000) { it })
                list.toString() shouldBe "LazyList(?)"
                list.head() shouldBe Maybe.Just(0)
                list.toString() shouldBe "LazyList(0, ?)"
            }

            it("should preserve the order and nulls of a sequential list after source mutations") {
                val expected = listOf(3, null, 1, 2)
                val source = LinkedList(expected)
                val list = LazyList.fromList(source)

                source[0] = 9
                list.head() shouldBe Maybe.Just(3)
                source.clear()
                list.toList() shouldBe expected
                list.toList() shouldBe expected
            }
        }

        context("laziness") {
            val naturals = LazyList.iterate(0) { it + 1 }

            it("should take from an infinite list") { naturals.take(3).toList() shouldBe listOf(0, 1, 2) }
            it("should map and bind an infinite list lazily") {
                (naturals fmap { it * 2 }).take(3).toList() shouldBe listOf(0, 2, 4)
                (naturals bind { lazyListOf(it, it) }).take(4).toList() shouldBe listOf(0, 0, 1, 1)
                (naturals bind { if (it % 2 == 0) LazyList.empty() else lazyListOf(it) }).take(2).toList() shouldBe listOf(1, 3)
            }
            it("should not evaluate elements that are never inspected") {
                var calls = 0
                val mapped = naturals fmap { calls++; it }
                calls shouldBe 0
                mapped.take(2).toList()
                calls shouldBe 2
            }
            it("should memoize successfully evaluated cells") {
                var calls = 0
                val list = LazyList.unfold(0) { s -> calls++; if (s < 3) Maybe.Just(Pair(s, s + 1)) else Maybe.None() }
                list.toList() shouldBe listOf(0, 1, 2)
                list.toList() shouldBe listOf(0, 1, 2)
                calls shouldBe 4
            }
            it("should retry failed cell evaluations and memoize the eventual result") {
                var calls = 0
                val list = LazyList.defer {
                    calls++
                    if (calls <= 2) error("Cell initialization failed")
                    LazyList.pure(1)
                }

                repeat(2) { attempt ->
                    shouldThrow<IllegalStateException> { list.uncons() }.message shouldBe "Cell initialization failed"
                    calls shouldBe attempt + 1
                }
                list.head() shouldBe Maybe.Just(1)
                list.head() shouldBe Maybe.Just(1)
                calls shouldBe 3
            }
            it("should show only the evaluated prefix") {
                val list = LazyList.cons(1) { LazyList.cons(1) { error("Rendering forced the tail") } }
                list.toString() shouldBe "LazyList(?)"
                list.take(2).toList()
                list.toString() shouldBe "LazyList(1, 1, ?)"
                lazyListOf(1, 2).also { it.toList() }.toString() shouldBe "LazyList(1, 2)"
            }
            it("should stop rendering when a tail revisits an evaluated cell") {
                lateinit var list: LazyList<Int>
                list = LazyList.cons(1) { list }

                list.head()
                list.toString() shouldBe "LazyList(1, ?)"
                list.drop(1).head()
                list.toString() shouldBe "LazyList(1, <cycle>)"
            }
            it("should reuse a single lazy cell throughout a large repeated prefix") {
                val ones = LazyList.repeat(1)
                val values = ones.asSequence().take(1_000_000)
                ones.toString() shouldBe "LazyList(?)"

                values.count { it == 1 } shouldBe 1_000_000
                val first = ones.step
                ones.cells().take(1_000_000).all { it === first } shouldBe true
                ones.head() shouldBe Maybe.Just(1)
                ones.toString() shouldBe "LazyList(1, <cycle>)"
            }
            it("should drop, takeWhile and repeat") {
                naturals.drop(5).take(2).toList() shouldBe listOf(5, 6)
                naturals.takeWhile { it < 3 }.toList() shouldBe listOf(0, 1, 2)
                LazyList.repeat("a").take(2).toList() shouldBe listOf("a", "a")
                naturals.drop(100_000).head() shouldBe Maybe.Just(100_000)
            }
            it("should concatenate lazily with an infinite list") { (lazyListOf(-1) + naturals).take(2).toList() shouldBe listOf(-1, 0) }
        }

        context("with fx") {
            it("should replay the block for every element") {
                LazyList.fx { lazyListOf(1, 2).bind() * lazyListOf(10, 100).bind() } shouldBe lazyListOf(10, 100, 20, 200)
            }
        }

        context("equality") {
            it("should equal itself without advancing an infinite list") {
                val list = LazyList.iterate(1) { error("Self-comparison evaluated the next element") }
                list.equals(list).shouldBeTrue()
            }

            it("should stop at a shared infinite tail after equal prefixes") {
                val shared = LazyList.iterate(1) { error("Comparison advanced the shared tail") }
                val left = LazyList.cons(0) { shared }
                val right = LazyList.cons(0) { shared }

                left.equals(right).shouldBeTrue()
            }

            it("should stop at a mismatch after equal prefixes on independent infinite lists") {
                val left = LazyList.cons(0) { LazyList.repeat(1) }
                val right = LazyList.cons(0) { LazyList.repeat(2) }

                left.equals(right) shouldBe false
            }

            it("should reject unequal prefixes without forcing the shared tail") {
                val shared = LazyList.defer<Int> { error("Comparison forced the shared tail") }
                val left = LazyList.cons(0) { shared }
                val right = LazyList.cons(1) { shared }

                left.equals(right) shouldBe false
            }

            it("should leave an unevaluated list unforced when compared with itself") {
                val list = lazyListOf(1, 2)
                list.equals(list).shouldBeTrue()
                list.toString() shouldBe "LazyList(?)"
            }

            it("should compare elements") {
                lazyListOf(1, 2) shouldBe listOf(1, 2).toLazyList()
                lazyListOf(1, 2) shouldNotBe lazyListOf(1, 3)
                lazyListOf(1, 2) shouldNotBe lazyListOf(1)
                lazyListOf(1, 2).hashCode() shouldBe lazyListOf(1, 2).hashCode()
                xs.uncons() shouldBe Maybe.Just(Pair(1, lazyListOf(2, 3)))
                LazyList.empty<Int>().isEmpty().shouldBeTrue()
            }

            it("should match list hashes for empty, unevaluated and concatenated lists") {
                val values = listOf(1, null, 2)
                val contiguous = LazyList.fromList(values)
                val concatenated = lazyListOf<Int?>(1, null) + lazyListOf<Int?>(2)

                LazyList.empty<Int>().hashCode() shouldBe emptyList<Int>().hashCode()
                contiguous.hashCode() shouldBe values.hashCode()
                concatenated.hashCode() shouldBe values.hashCode()
                concatenated shouldBe contiguous
                concatenated.hashCode() shouldBe values.hashCode()
            }
        }
    }
})
