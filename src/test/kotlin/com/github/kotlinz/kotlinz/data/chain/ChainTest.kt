package com.github.kotlinz.kotlinz.data.chain

import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.data.io.IOMonad
import com.github.kotlinz.kotlinz.data.ior.Ior
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.listk.ListKApplicative
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeApplicative
import com.github.kotlinz.kotlinz.data.monoid.SumMonoid
import com.github.kotlinz.kotlinz.law.AlignLaw
import com.github.kotlinz.kotlinz.law.ApplicativeLaw
import com.github.kotlinz.kotlinz.law.FoldableLaw
import com.github.kotlinz.kotlinz.law.FunctorLaw
import com.github.kotlinz.kotlinz.law.MonadLaw
import com.github.kotlinz.kotlinz.law.MonoidLaw
import com.github.kotlinz.kotlinz.law.SemialignLaw
import com.github.kotlinz.kotlinz.law.TraversableLaw
import com.github.kotlinz.kotlinz.law.ZipLaw
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.util.LinkedList

class ChainTest : DescribeSpec({
    describe("Chain") {
        val xs = Chain.one(1) + chainOf(2) + Chain.empty() + chainOf(3)
        val f = { x: Int -> chainOf(x, x * 10) }
        val g = { x: Int -> if (x > 5) Chain.empty() else Chain.one(x + 1) }

        context("as Functor and Applicative") {
            it("should satisfy functor laws") { FunctorLaw(object : ChainFunctor {}).assertSatisfyingFunctorLaw(xs, { it + 1 }, { it * 2 }) }
            it("should satisfy applicative laws") {
                ApplicativeLaw(object : ChainApplicative {}).assertSatisfyingApplicativeLaw(xs, 1, chainOf({ x: Int -> x + 1 }), chainOf({ x: Int -> x * 2 }, { x: Int -> x - 1 }), { x: Int -> x * 3 })
            }
            it("should map and apply") {
                (xs fmap { it * 2 }) shouldBe chainOf(2, 4, 6)
                (chainOf(1, 2) ap chainOf({ x: Int -> x + 1 }, { x: Int -> x * 2 })) shouldBe chainOf(2, 3, 2, 4)
            }
            it("should skip the function source when applying to an empty chain") {
                val functions = TraversalCountingLinkedList(listOf({ x: Int -> x + 1 }))

                (Chain.empty<Int>() ap functions.toChain()) shouldBe Chain.empty<Int>()
                functions.iteratorStarts shouldBe 0
                functions.indexedReads shouldBe 0
            }
        }

        context("as Monad") {
            val law = MonadLaw(object : ChainMonad {})
            it("should satisfy left identity") { law.leftIdentity(1, f).shouldBeTrue() }
            it("should satisfy right identity") { law.rightIdentity(xs).shouldBeTrue() }
            it("should satisfy associativity") { law.associativity(xs, f, g).shouldBeTrue() }
            it("should bind every element") { (xs bind f) shouldBe chainOf(1, 10, 2, 20, 3, 30) }
            it("should flatten with join") { Chain.join(chainOf(xs, Chain.empty(), xs)) shouldBe chainOf(1, 2, 3, 1, 2, 3) }
            it("should replay fx for every element") { Chain.fx { chainOf(1, 2).bind() * chainOf(10, 100).bind() } shouldBe chainOf(10, 100, 20, 200) }
        }

        context("as Foldable and Traversable") {
            val foldable = object : ChainFoldable {}
            val maybe = object : MaybeApplicative {}
            val positive = { x: Int -> if (x > 0) Maybe.Just(x) else Maybe.None<Int>() }

            it("should satisfy foldable laws") { FoldableLaw(foldable).assertSatisfyingFoldableLaw(xs) }
            it("should satisfy traversable laws") { TraversableLaw(object : ChainTraversable {}).assertSatisfyingTraversableLaw(xs, positive) { listKOf(it, -it) } }
            it("should fold") {
                xs.foldl("") { acc, x -> acc + x } shouldBe "123"
                xs.foldr("") { x, acc -> acc + x } shouldBe "321"
                xs.foldMap(SumMonoid::class.java) { SumMonoid(it) } shouldBe SumMonoid(6)
            }
            it("should read only the first element for firstOrNone") {
                val values = CountingList()
                val leaf = Chain.fromList(values)

                foldable.firstOrNone(leaf + leaf) shouldBe Maybe.Just(0)
                foldable.firstOrNone(chainOf(null, 1)) shouldBe Maybe.Just<Int?>(null)
                values.reads shouldBe 1
            }
            it("should share one cursor across repeated firstOrNone and uncons calls") {
                val values = listOf(1, null, 3)
                val linked = TraversalCountingLinkedList(values)
                val rest = values.fold(Chain.fromList(linked)) { remaining, expected ->
                    val appended = remaining.append(4).append(5)
                    foldable.firstOrNone(appended) shouldBe Maybe.Just(expected)
                    foldable.firstOrNone(remaining) shouldBe Maybe.Just(expected)
                    foldable.firstOrNone(remaining) shouldBe Maybe.Just(expected)
                    val (head, tail) = (remaining.uncons() as Maybe.Just).value
                    head shouldBe expected
                    tail
                }

                foldable.firstOrNone(rest) shouldBe Maybe.None()
                linked.steps shouldBe values.size
                linked.iteratorStarts shouldBe 1
                linked.indexedReads shouldBe 0
            }
            it("should stop reading at the first Just even when it contains null") {
                val values = CountingList()
                val result = foldable.firstMap(Chain.fromList(values)) {
                    if (it == 2) Maybe.Just<String?>(null) else Maybe.None()
                }

                result shouldBe Maybe.Just<String?>(null)
                values.reads shouldBe 3
            }
            it("should return None for empty chains and unsuccessful searches") {
                val empty = Chain.empty<Int>()
                foldable.firstOrNone(empty) shouldBe Maybe.None()
                foldable.firstMap(empty, positive) shouldBe Maybe.None()
                foldable.firstMap(chainOf(-1, 0), positive) shouldBe Maybe.None()
            }
            it("should fold empty and singleton chains from the right") {
                Chain.empty<Int>().foldr("end") { _, _ -> error("Unexpected reducer call") } shouldBe "end"
                Chain.one(1).foldr("end") { x, acc -> "($x $acc)" } shouldBe "(1 end)"
            }
            it("should reduce each element as it is read from the right") {
                val values = CountingList()
                val wrapped = object : List<Int> by values, RandomAccess {}
                val result = Chain.fromList(wrapped).foldr(0L) { x, acc ->
                    check(values.reads == values.size - x)
                    acc + x
                }

                values.reads shouldBe values.size
                result shouldBe 499_999_500_000L
            }
            it("should fold only the remaining linked list elements between other segments") {
                val values = TraversalCountingLinkedList(listOf(0, 1, 2, 3))
                val (_, tail) = (Chain.fromList(values).uncons() as Maybe.Just).value
                val (_, rest) = (tail.uncons() as Maybe.Just).value
                val chain = Chain.one(1) + (rest + chainOf(4, 5))
                val visited = mutableListOf<Int>()

                chain.foldr("end") { x, acc ->
                    visited.add(x)
                    "($x $acc)"
                } shouldBe "(1 (2 (3 (4 (5 end)))))"
                visited shouldBe listOf(5, 4, 3, 2, 1)
                values.reverseSteps shouldBe 2
                values.indexedReads shouldBe 0
                rest.uncons() shouldBe Maybe.Just(Pair(2, Chain.one(3)))
            }
            it("should fold a shared linked list remainder twice without advancing its split cursor") {
                val values = TraversalCountingLinkedList(listOf(0, 1, 2))
                val (_, rest) = (values.toChain().uncons() as Maybe.Just).value

                foldable.foldr("", { x, acc -> acc + x }, rest + rest) shouldBe "2121"
                values.steps shouldBe 1
                values.reverseSteps shouldBe 4
                rest.uncons() shouldBe Maybe.Just(Pair(1, Chain.one(2)))
            }
            it("should invoke callbacks right to left and run effects left to right") {
                val callbacks = mutableListOf<Int>()
                val effects = mutableListOf<Int>()
                val result = xs.traverse(object : IOMonad {}) { value ->
                    callbacks.add(value)
                    IO {
                        effects.add(value)
                        value * 10
                    }
                }

                callbacks shouldBe listOf(3, 2, 1)
                effects shouldBe emptyList<Int>()
                IO.narrow(result).unsafeRun() shouldBe chainOf(10, 20, 30)
                effects shouldBe listOf(1, 2, 3)
            }

            it("should return one empty result without invoking the callback") {
                val result = Chain.empty<Int>().traverse<ListK.T, Int>(object : ListKApplicative {}) { error("Unexpected callback") }
                result shouldBe listKOf(Chain.empty<Int>())
            }

            it("should keep branches independent and in input order") {
                val result = chainOf(1, 2).traverse(object : ListKApplicative {}) { listKOf(it, -it) }
                result shouldBe listKOf(chainOf(1, 2), chainOf(1, -2), chainOf(-1, 2), chainOf(-1, -2))
            }

            it("should traverse and sequence") {
                xs.traverse(maybe, positive) shouldBe Maybe.Just(xs)
                chainOf(1, -1).traverse(maybe, positive) shouldBe Maybe.None()
                Chain.sequence(maybe, chainOf(Maybe.Just(1), Maybe.Just(2))) shouldBe Maybe.Just(chainOf(1, 2))
            }
        }

        context("as Monoid") {
            val type = Chain::class.java as Class<Chain<Int>>

            it("should satisfy laws") { MonoidLaw(type).assertSatisfyingMonoidLaw(xs, chainOf(4), Chain.empty()) }
            it("should offer a first-class monoid") { Chain.monoid<Int>().combine(chainOf(1), chainOf(2)) shouldBe chainOf(1, 2) }
        }

        context("as Semialign, Align and Zip") {
            val ys = chainOf(10)
            val zs = chainOf(100, 200)
            it("should satisfy semialign laws") { SemialignLaw(object : ChainSemialign {}).assertSatisfyingSemialignLaw(xs, ys, zs, { it + 1 }, { it * 2 }) }
            it("should satisfy align laws") { AlignLaw(object : ChainAlign {}).assertSatisfyingAlignLaw(xs) }
            it("should satisfy zip laws") { ZipLaw(object : ChainZip {}).assertSatisfyingZipLaw(xs, ys, zs) }
            it("should align null elements and keep the unmatched suffix on either side") {
                val left = Chain.one<Int?>(null).append(2).append(null)
                val right = chainOf("a", null)

                (left align right) shouldBe chainOf<Ior<Int?, String?>>(Ior.both(null, "a"), Ior.both(2, null), Ior.left(null))
                (right align left) shouldBe chainOf<Ior<String?, Int?>>(Ior.both("a", null), Ior.both(null, 2), Ior.right(null))
            }
            it("should align empty inputs") {
                val empty = Chain.empty<Int>()
                val values = chainOf(1, 2)
                val semialign = object : ChainSemialign {}

                semialign.alignWith({ error("Empty alignment must not call the callback") }, empty, empty).isEmpty().shouldBeTrue()
                (values align empty) shouldBe chainOf<Ior<Int, Int>>(Ior.left(1), Ior.left(2))
                (empty align values) shouldBe chainOf<Ior<Int, Int>>(Ior.right(1), Ior.right(2))
            }
            it("should apply the callback in order as large concatenated inputs are read") {
                val leftValues = CountingList()
                val rightValues = CountingList()
                val left = Chain.fromList(leftValues).append(-1)
                val right = Chain.fromList(rightValues).append(-2)
                val semialign = object : ChainSemialign {}
                var callbacks = 0

                val result = semialign.alignWith({ value ->
                    when (val index = callbacks++) {
                        0 -> {
                            leftValues.reads shouldBe 1
                            rightValues.reads shouldBe 1
                            value shouldBe Ior.both(0, 0)
                        }
                        leftValues.size -> value shouldBe Ior.both(-1, -2)
                        else -> check(value == Ior.both(index, index))
                    }
                    callbacks - 1
                }, left, right)

                callbacks shouldBe left.size
                result shouldBe Chain.fromList((0 until left.size).toList())
            }
            it("should zip") {
                (xs zip chainOf("a", "b")) shouldBe chainOf(Pair(1, "a"), Pair(2, "b"))
                (chainOf("a", "b") zip xs) shouldBe chainOf(Pair("a", 1), Pair("b", 2))
                Chain.nil<Int>() shouldBe Chain.empty()
            }
            it("should zipWith in order up to the shorter chain") {
                xs.zipWith(zs) { a, b -> a - b } shouldBe chainOf(-99, -198)
                zs.zipWith(xs) { a, b -> a - b } shouldBe chainOf(99, 198)
            }
            it("should read no elements when either chain is empty") {
                val values = CountingList()
                val large = Chain.fromList(values)
                val empty = Chain.empty<Int>()
                val combine = { _: Int, _: Int -> error("Empty zip must not combine elements") }

                large.zipWith(empty, combine).isEmpty().shouldBeTrue()
                empty.zipWith(large, combine).isEmpty().shouldBeTrue()
                values.reads shouldBe 0
            }
            it("should read and combine only the first element when either chain is a singleton") {
                val values = CountingList()
                val large = Chain.fromList(values)
                val single = Chain.one(10)
                var combinations = 0
                val combine = { a: Int, b: Int ->
                    combinations++
                    a - b
                }

                large.zipWith(single, combine) shouldBe Chain.one(-10)
                values.reads shouldBe 1
                combinations shouldBe 1

                single.zipWith(large, combine) shouldBe Chain.one(10)
                values.reads shouldBe 2
                combinations shouldBe 2
            }
        }

        context("iterator") {
            it("should preserve nullable elements across repeated hasNext calls and mixed nodes") {
                val linked = LinkedList(listOf(3, null)).toChain()
                val chain = Chain.one<Int?>(null) + chainOf(1, null) + linked.prepend(2).append(null)
                val iterator = chain.iterator()

                listOf(null, 1, null, 2, 3, null, null).forEach { expected ->
                    iterator.hasNext().shouldBeTrue()
                    iterator.hasNext().shouldBeTrue()
                    iterator.next() shouldBe expected
                }
                iterator.hasNext() shouldBe false
                iterator.hasNext() shouldBe false
                shouldThrow<NoSuchElementException> { iterator.next() }
            }
            it("should reject next on an empty chain") {
                shouldThrow<NoSuchElementException> { Chain.empty<Int>().iterator().next() }
            }
        }

        context("structure") {
            it("should prepend and append") { chainOf(2).prepend(1).append(3) shouldBe chainOf(1, 2, 3) }
            it("should track size") {
                xs.size shouldBe 3
                Chain.empty<Int>().isEmpty().shouldBeTrue()
            }
            it("should reject doubling a shared chain when its size would overflow") {
                var shared = Chain.one(1)
                repeat(30) { shared = shared + shared }
                shared.size shouldBe (1 shl 30)

                shouldThrow<ArithmeticException> { shared + shared }
            }
            it("should allow concatenation up to the maximum Int size") {
                val single = Chain.one(1)
                var largest = single
                repeat(30) { largest = largest + largest + single }
                largest.size shouldBe Int.MAX_VALUE

                shouldThrow<ArithmeticException> { largest + single }
            }
            it("should uncons") {
                xs.uncons() shouldBe Maybe.Just(Pair(1, chainOf(2, 3)))
                (chainOf(1, 2) + chainOf(3)).uncons() shouldBe Maybe.Just(Pair(1, chainOf(2, 3)))
                Chain.empty<Int>().uncons() shouldBe Maybe.None()
            }
            it("should drain a linked list with a single sequential traversal") {
                val values = 0 until 1_000
                val linked = TraversalCountingLinkedList(values.toList())
                val chain = Chain.fromList(linked)
                linked.steps shouldBe 0

                val rest = values.fold(chain) { remaining, expected ->
                    val (head, tail) = (remaining.uncons() as Maybe.Just).value
                    head shouldBe expected
                    tail.size shouldBe values.last - expected
                    tail
                }
                rest.uncons() shouldBe Maybe.None()
                linked.steps shouldBe values.count()
                linked.iteratorStarts shouldBe 1
                linked.indexedReads shouldBe 0
            }
            it("should split and iterate a linked list remainder independently") {
                val chain = Chain.fromList(LinkedList(listOf(1, null, 3))).append(4)
                val (_, remainder) = (chain.uncons() as Maybe.Just).value
                val (head, tail) = (remainder.uncons() as Maybe.Just).value

                head shouldBe null
                tail.uncons() shouldBe Maybe.Just(Pair(3, Chain.one(4)))
                remainder.toList() shouldBe listOf(null, 3, 4)
                remainder.uncons() shouldBe Maybe.Just(Pair(null, chainOf(3, 4)))
                chain.uncons() shouldBe Maybe.Just(Pair(1, chainOf(null, 3, 4)))
            }
            it("should split an array-backed list using its sublist view") {
                var slices = 0
                val values = object : ArrayList<Int>(listOf(1, 2, 3)) {
                    override fun subList(fromIndex: Int, toIndex: Int): MutableList<Int> {
                        slices++
                        return super.subList(fromIndex, toIndex)
                    }
                }
                val chain = Chain.fromList(values)

                chain.uncons() shouldBe Maybe.Just(Pair(1, chainOf(2, 3)))
                slices shouldBe 1
            }
            it("should drain nested concatenations with wrapped lists in order") {
                val nested = ((chainOf(1, 2) + Chain.one(3)) + (chainOf(4) + chainOf(5, 6))) + chainOf(7, 8)
                val rest = (1..8).fold(nested) { remaining, expected ->
                    val (head, tail) = (remaining.uncons() as Maybe.Just).value
                    head shouldBe expected
                    tail
                }
                rest.uncons() shouldBe Maybe.None()
            }
            it("should drain a deep chain of singleton appends in order") {
                val values = 1..100_000
                val deep = values.fold(Chain.empty<Int>()) { acc, value -> acc append value }
                val rest = values.fold(deep) { remaining, expected ->
                    val (head, tail) = (remaining.uncons() as Maybe.Just).value
                    head shouldBe expected
                    tail.size shouldBe values.last - expected
                    tail
                }
                rest.uncons() shouldBe Maybe.None()
            }
            it("should be stack safe for deep chains") {
                val deep = (1..100_000).fold(Chain.empty<Int>()) { acc, i -> acc append i }
                val deepLeft = (1..100_000).fold(Chain.empty<Int>()) { acc, i -> acc prepend i }
                deep.size shouldBe 100_000
                val iterator = deep.iterator()
                repeat(deep.size) { check(iterator.next() == it + 1) }
                iterator.hasNext() shouldBe false
                deep.foldl(0L) { acc, i -> acc + i } shouldBe 5_000_050_000L
                deep.foldr(100_000) { i, expected ->
                    check(i == expected)
                    expected - 1
                } shouldBe 0
                deepLeft.foldr(1) { i, expected ->
                    check(i == expected)
                    expected + 1
                } shouldBe 100_001
                deepLeft.uncons().fmap { it.first } shouldBe Maybe.Just(100_000)
                deep.uncons().fmap { it.second.size } shouldBe Maybe.Just(99_999)
            }
            it("should implement equals, hashCode and toString") {
                xs shouldBe chainOf(1, 2, 3)
                xs shouldNotBe chainOf(1, 2)
                xs.hashCode() shouldBe chainOf(1, 2, 3).hashCode()
                xs.toString() shouldBe "Chain(1, 2, 3)"
                listOf(1, 2).toChain() shouldBe chainOf(1, 2)
            }
            it("should preserve the size and elements of a list snapshot after the original is edited") {
                val editable = arrayListOf(1, 2)
                val snapshot = editable.toList().toChain()

                editable.add(3)

                snapshot.size shouldBe 2
                snapshot.toList() shouldBe listOf(1, 2)
            }
            it("should match list hashes for empty, wrapped and concatenated chains") {
                val values = listOf(1, null, 2)
                val wrapped = Chain.fromList(values)
                val concatenated = Chain.one<Int?>(1).append(null).append(2)

                Chain.empty<Int>().hashCode() shouldBe emptyList<Int>().hashCode()
                concatenated shouldBe wrapped
                wrapped.hashCode() shouldBe values.hashCode()
                concatenated.hashCode() shouldBe values.hashCode()
            }
            it("should hash a repeatedly doubled singleton once per call") {
                var calls = 0
                val element = object {
                    override fun hashCode(): Int {
                        check(++calls <= 1)
                        return 1
                    }
                }
                var doubled = Chain.one(element)
                repeat(30) { doubled += doubled }

                doubled.hashCode()
                calls shouldBe 1
            }
            it("should observe mutable elements in shared segments on each hash call") {
                val value = mutableListOf(1)
                val shared = chainOf(value)
                val chain = shared + Chain.one(mutableListOf(2)) + shared

                chain.hashCode() shouldBe listOf(listOf(1), listOf(2), listOf(1)).hashCode()
                value.add(3)
                chain.hashCode() shouldBe listOf(listOf(1, 3), listOf(2), listOf(1, 3)).hashCode()
            }
            it("should hash a shared linked list remainder in order across different groupings") {
                val (_, rest) = (LinkedList(listOf(0, null, 2)).toChain().uncons() as Maybe.Just).value
                val prefix = chainOf<Int?>(1, 3)
                val expected = listOf(1, 3, null, 2, null, 2).hashCode()

                ((prefix + rest) + rest).hashCode() shouldBe expected
                (prefix + (rest + rest)).hashCode() shouldBe expected
            }
            it("should compare a chain to itself without reading shared elements") {
                val values = CountingList()
                val leaf = Chain.fromList(values.subList(0, 2))
                val shared = leaf + leaf

                shared.equals(shared).shouldBeTrue()
                values.reads shouldBe 0
            }
            it("should skip a shared prefix before comparing different suffixes") {
                val values = object : AbstractList<Int>() {
                    override val size = 1
                    override fun get(index: Int): Int = error("Unexpected read of the shared prefix")
                }
                var prefix = values.toChain()
                repeat(30) { prefix += prefix }

                (prefix.append(1) == prefix.append(2)) shouldBe false
            }
            it("should skip a shared segment across different concatenation boundaries") {
                val values = CountingList()
                val shared = values.subList(0, 2).toChain()
                val left = chainOf(1, 2) + shared + chainOf(3, 4)
                val right = Chain.one(1) + (Chain.one(2) + (shared + Chain.one(3).append(4)))

                (left == right).shouldBeTrue()
                (right == left).shouldBeTrue()
                values.reads shouldBe 0
            }
            it("should compare independently doubled elements only once per equality check") {
                var comparisons = 0
                class Element {
                    override fun equals(other: Any?): Boolean {
                        check(++comparisons <= 2)
                        return other is Element
                    }
                    override fun hashCode(): Int = 0
                }
                fun doubled() = (1..30).fold(Chain.one(Element())) { chain, _ -> chain + chain }
                val left = doubled()
                val right = doubled()

                (left == right).shouldBeTrue()
                comparisons shouldBe 1
                (left == right).shouldBeTrue()
                comparisons shouldBe 2
            }
            it("should reuse differently grouped segments only when both nodes match") {
                val values = CountingList()
                val left = values.subList(0, 3).toChain()
                val right = Chain.one(0) + chainOf(1, 2)

                (left + left == right + right).shouldBeTrue()
                values.reads shouldBe 3
                (left + left + left == right + right + chainOf(0, 9, 2)) shouldBe false
                values.reads shouldBe 8
            }
            it("should hash and compare deeply nested chains in either direction without recursion") {
                val appended = (1..100_000).fold(Chain.empty<Int>()) { acc, i -> acc.append(i) }
                val prepended = (100_000 downTo 1).fold(Chain.empty<Int>()) { acc, i -> acc.prepend(i) }

                val expectedHash = (1..100_000).toList().hashCode()
                appended.hashCode() shouldBe expectedHash
                prepended.hashCode() shouldBe expectedHash
                (appended == prepended).shouldBeTrue()
                (prepended == appended).shouldBeTrue()
            }
            it("should compare distinct chains by element order regardless of grouping") {
                val leftGrouped = (Chain.one(1) + Chain.one(2)) + Chain.one(3)
                val rightGrouped = Chain.one(1) + (Chain.one(2) + Chain.one(3))
                val reordered = Chain.one(1) + (Chain.one(3) + Chain.one(2))

                leftGrouped.equals(rightGrouped).shouldBeTrue()
                leftGrouped.equals(reordered) shouldBe false
            }
        }
    }
})

private class CountingList : AbstractList<Int>() {
    override val size = 1_000_000
    var reads = 0
        private set

    override fun get(index: Int): Int {
        require(index in indices)
        reads++
        return index
    }
}

private class TraversalCountingLinkedList<A>(values: Collection<A>) : LinkedList<A>(values) {
    var steps = 0
        private set
    var reverseSteps = 0
        private set
    var iteratorStarts = 0
        private set
    var indexedReads = 0
        private set

    override fun get(index: Int): A {
        indexedReads++
        return super.get(index)
    }

    override fun listIterator(index: Int): MutableListIterator<A> {
        iteratorStarts++
        val cursor = super.listIterator(index)
        return object : MutableListIterator<A> by cursor {
            override fun next(): A = cursor.next().also { steps++ }
            override fun previous(): A = cursor.previous().also { reverseSteps++ }
        }
    }
}
