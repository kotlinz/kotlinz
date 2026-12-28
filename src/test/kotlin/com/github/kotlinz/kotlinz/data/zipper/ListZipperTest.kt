package com.github.kotlinz.kotlinz.data.zipper

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.data.io.IOMonad
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeApplicative
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoid.SumMonoid
import com.github.kotlinz.kotlinz.data.nonemptylist.NonEmptyList
import com.github.kotlinz.kotlinz.data.nonemptylist.nonEmptyListOf
import com.github.kotlinz.kotlinz.law.ComonadLaw
import com.github.kotlinz.kotlinz.law.Foldable1Law
import com.github.kotlinz.kotlinz.law.FoldableLaw
import com.github.kotlinz.kotlinz.law.FunctorLaw
import com.github.kotlinz.kotlinz.law.Traversable1Law
import com.github.kotlinz.kotlinz.law.TraversableLaw
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.util.concurrent.CopyOnWriteArrayList

class ListZipperTest : DescribeSpec({
    describe("ListZipper") {
        val z = ListZipper(listOf(1, 2), 3, listOf(4, 5))
        val samples = listOf(z, ListZipper.of(1), ListZipper.of(1, 2), ListZipper(listOf(1, 2), 3, listOf()))
        val positive = { x: Int -> if (x > 0) Maybe.Just(x) else Maybe.None<Int>() }

        context("snapshot storage") {
            it("should return null when the source is cleared just before the snapshot") {
                val source = object : CopyOnWriteArrayList<Int>(listOf(1, 2, 3)) {
                    override fun toArray(): Array<Any?> {
                        clear()
                        return super.toArray()
                    }
                }

                ListZipper.fromList(source) shouldBe null
            }

            it("should snapshot both sides at construction") {
                val lefts = mutableListOf(1, 2)
                val rights = mutableListOf(4, 5)
                val zipper = ListZipper(lefts, 3, rights)

                lefts.clear()
                rights.clear()

                zipper.toList() shouldBe listOf(1, 2, 3, 4, 5)
                zipper.left() shouldBe z.left()
                zipper.right() shouldBe z.right()
            }
            it("should snapshot the tail of a non-empty list") {
                val tail = mutableListOf(2, 3)
                val zipper = ListZipper.fromNonEmptyList(NonEmptyList(1, tail))

                tail.clear()

                zipper.toList() shouldBe listOf(1, 2, 3)
                zipper.right() shouldBe Maybe.Just(ListZipper(listOf(1), 2, listOf(3)))
            }
            it("should snapshot replacement sides when copying a cursor position") {
                val lefts = mutableListOf(1, 2)
                val rights = mutableListOf(4, 5)
                val zipper = ListZipper.of(0, 3).end().copy(lefts = lefts, rights = rights)

                lefts.clear()
                rights.clear()

                zipper.toList() shouldBe listOf(1, 2, 3, 4, 5)
                zipper.left() shouldBe z.left()
                zipper.right() shouldBe z.right()
            }
            it("should prevent changes through exposed side lists") {
                listOf(z, z.start().moveTo(z.index)).forEach { zipper ->
                    val (lefts, focus, rights) = zipper
                    listOf(lefts, rights).forEach { side ->
                        if (side is MutableList) {
                            shouldThrow<UnsupportedOperationException> { side[0] = 99 }
                        }
                    }
                    focus shouldBe 3
                    zipper.toList() shouldBe listOf(1, 2, 3, 4, 5)
                }
            }
        }

        context("navigation") {
            it("should move left and right") {
                z.left() shouldBe Maybe.Just(ListZipper(listOf(1), 2, listOf(3, 4, 5)))
                z.right() shouldBe Maybe.Just(ListZipper(listOf(1, 2, 3), 4, listOf(5)))
                ListZipper.of(1, 2).left() shouldBe Maybe.None()
                ListZipper(listOf(1), 2, listOf()).right() shouldBe Maybe.None()
            }
            it("should move onto and past null in both directions") {
                val start = ListZipper.of<String?>("a", null, "b")
                val middle = ListZipper<String?>(listOf("a"), null, listOf("b"))
                val end = ListZipper<String?>(listOf("a", null), "b", emptyList())

                start.right() shouldBe Maybe.Just(middle)
                (start.right() bind { it.right() }) shouldBe Maybe.Just(end)
                end.left() shouldBe Maybe.Just(middle)
                (end.left() bind { it.left() }) shouldBe Maybe.Just(start)
            }
            it("should keep returned positions independent of the original lists and later moves") {
                val right = mutableListOf(4, 5)
                val original = ListZipper(listOf(1, 2), 3, right)
                val moved = (original.right() as Maybe.Just).value

                right[1] = 9
                moved.end().toList() shouldBe listOf(1, 2, 3, 4, 5)
                moved.copy(focus = 40).start().toList() shouldBe listOf(1, 2, 3, 40, 5)
                moved.copy(rights = listOf(6)).end().toList() shouldBe listOf(1, 2, 3, 4, 6)
                moved shouldBe ListZipper(listOf(1, 2, 3), 4, listOf(5))
            }
            it("should move across null elements") {
                val first = ListZipper.fromList(listOf(null, 1, null))!!
                val middle = (first.right() as Maybe.Just).value
                middle.left() shouldBe Maybe.Just(first)
                middle.right() shouldBe Maybe.Just(ListZipper(listOf(null, 1), null, emptyList()))
                middle.toNonEmptyList() shouldBe nonEmptyListOf(null, 1, null)
            }
            it("should jump to positions") {
                z.start() shouldBe ListZipper(listOf(), 1, listOf(2, 3, 4, 5))
                z.end() shouldBe ListZipper(listOf(1, 2, 3, 4), 5, listOf())
                z.moveTo(1).focus shouldBe 2
                z.moveTo(99).focus shouldBe 5
                z.index shouldBe 2
                z.size shouldBe 5
            }
            it("should modify and set the focus") {
                z.modify { it * 10 } shouldBe ListZipper(listOf(1, 2), 30, listOf(4, 5))
                z.set(0).toList() shouldBe listOf(1, 2, 0, 4, 5)
            }
            it("should edit every focus while preserving saved positions") {
                val size = 20_000
                val original = ListZipper.fromList(List(size) { 0 })!!
                var current = original
                var halfway = original

                repeat(size - 1) { index ->
                    current = (current.set(index + 1).right() as Maybe.Just).value
                    if (current.index == size / 2) halfway = current
                }
                current = current.set(size)

                current.toList() shouldBe (1..size).toList()
                current.lefts shouldBe (1 until size).toList()
                current.rights shouldBe emptyList<Int>()
                original.toList() shouldBe List(size) { 0 }
                halfway.lefts shouldBe (1..size / 2).toList()
                halfway.focus shouldBe 0
                halfway.rights shouldBe List(size - size / 2 - 1) { 0 }
                halfway.end().toList() shouldBe (1..size / 2).toList() + List(size / 2) { 0 }
                current.start().toList() shouldBe (1..size).toList()
            }
            it("should keep independent edits when moving left from a saved position") {
                val original = ListZipper.of<String?>("a", "b", "c").end()
                val edited = (original.set(null).left() as Maybe.Just).value
                val changedAgain = edited.end().set("d").start()

                original.toList() shouldBe listOf("a", "b", "c")
                edited.toList() shouldBe listOf("a", "b", null)
                edited.end().focus shouldBe null
                changedAgain.toList() shouldBe listOf("a", "b", "d")
            }
            it("should convert from and to lists") {
                ListZipper.fromList(listOf(1, 2)) shouldBe ListZipper.of(1, 2)
                ListZipper.fromList(listOf<Int>()) shouldBe null
                nonEmptyListOf(1, 2).toListZipper() shouldBe ListZipper.of(1, 2)
                z.toNonEmptyList() shouldBe nonEmptyListOf(1, 2, 3, 4, 5)
                ListZipper.of(1, 2).toNonEmptyList() shouldBe nonEmptyListOf(1, 2)
            }
        }

        it("should preserve a null head when converting from a list") {
            ListZipper.fromList(listOf<String?>(null, "x")) shouldBe ListZipper.of(null, "x")
        }

        it("should preserve element order when converting to a non-empty list and back") {
            val values = listOf(null, "a", "b", null, "c")
            val zipper = ListZipper(values.take(2), values[2], values.drop(3))

            zipper.toNonEmptyList().toList() shouldBe values
            zipper.toNonEmptyList().toListZipper().moveTo(zipper.index) shouldBe zipper
        }

        fun editPositions(original: ListZipper<Int?>, values: List<Int?>) =
            values.runningFold(original) { zipper, value ->
                val edited = zipper.set(value)
                if (edited.index == edited.size - 1) edited else (edited.right() as Maybe.Just).value
            }

        context("equality") {
            it("should compare independent dense edits across saved positions") {
                val values = List(513) { index -> if (index % 3 == 0) null else index }
                fun snapshots() = editPositions(ListZipper.fromList(List<Int?>(values.size) { -1 })!!, values)
                val first = snapshots()
                val second = snapshots()

                listOf(values.size / 2, values.size).forEach { step ->
                    (first[step] == second[step]) shouldBe true
                    first[step].hashCode() shouldBe second[step].hashCode()
                }
                val middle = first.last().moveTo(values.size / 2)
                (middle == second.last().moveTo(middle.index)) shouldBe true
                (middle == second.last()) shouldBe false
            }
            it("should compare mixed edits and original ranges like ordinary lists") {
                val edited = ListZipper.of<Int?>(1, 2, 3, 4, 5, 6, 7).moveTo(1).set(null).moveTo(5).set(8).moveTo(3)
                val fresh = ListZipper(listOf(1, null, 3), 4, listOf(5, 8, 7))

                (edited == fresh) shouldBe true
                edited.hashCode() shouldBe fresh.hashCode()
                (edited.lefts == listOf(1, null, 3)) shouldBe true
                (listOf(5, 8, 7) == edited.rights) shouldBe true
                (edited == edited.end().set(null).moveTo(3)) shouldBe false
            }
            it("should stop comparing at the first mismatch") {
                val later = object {
                    override fun equals(other: Any?): Boolean = error("Compared past the mismatch")
                    override fun hashCode(): Int = 0
                }
                val edited = ListZipper.of<Any>(0, 1, later).moveTo(1).set(2).start()

                (edited == ListZipper.of<Any>(0, 1, 3)) shouldBe false
            }
        }

        context("hashCode") {
            it("should match fresh zippers and standard list hashes after dense edits") {
                val values = List(513) { index -> if (index % 3 == 0) null else index }
                val original = ListZipper.fromList(List<Int?>(values.size) { -1 })!!
                val edited = editPositions(original, values).last()

                listOf(0, values.size / 2, values.lastIndex).forEach { index ->
                    val lefts = values.take(index)
                    val rights = values.drop(index + 1)
                    val fresh = ListZipper(lefts, values[index], rights)
                    val moved = edited.moveTo(index)

                    moved shouldBe fresh
                    moved.hashCode() shouldBe fresh.hashCode()
                    moved.lefts.hashCode() shouldBe lefts.hashCode()
                    moved.rights.hashCode() shouldBe rights.hashCode()
                }
            }
            it("should recompute side hashes when elements change") {
                val element = mutableListOf(1)
                val zipper = ListZipper.of(element, emptyList<Int>()).end()
                val before = zipper.hashCode()

                element.add(2)

                zipper.hashCode() shouldBe ListZipper.of(listOf(1, 2), emptyList<Int>()).end().hashCode()
                zipper.hashCode() shouldNotBe before
            }
        }

        it("should convert dense edits and pending focus changes without altering saved positions") {
            val values = List(513) { index -> if (index % 3 == 0) null else index }
            val original = ListZipper.fromList(List<Int?>(values.size) { -1 })!!
            val positions = editPositions(original, values)
            val middle = values.size / 2
            val edited = positions.last()

            fun assertConversions(zipper: ListZipper<Int?>, expected: List<Int?>) {
                zipper.toList() shouldBe expected
                zipper.toNonEmptyList().toList() shouldBe expected
            }

            assertConversions(edited.moveTo(middle).set(null), values.toMutableList().apply { set(middle, null) })
            assertConversions(edited.start().set(42), listOf(42) + values.drop(1))
            assertConversions(edited, values)
            assertConversions(positions[middle], values.take(middle) + List(values.size - middle) { -1 })
            assertConversions(original, List(values.size) { -1 })
        }

        context("as Functor") {
            it("should satisfy laws") { FunctorLaw(object : ListZipperFunctor {}).assertSatisfyingFunctorLaw(z, { it + 1 }, { it * 2 }) }
            it("should keep the focus position") { (z fmap { it * 2 }) shouldBe ListZipper(listOf(2, 4), 6, listOf(8, 10)) }
            it("should map dense edits in list order and preserve saved positions") {
                val values = List(513) { index -> if (index % 3 == 0) null else index }
                val original = ListZipper.fromList(List<Int?>(values.size) { -1 })!!
                val positions = editPositions(original, values)
                val middle = values.size / 2
                val edited = positions.last()

                listOf(edited, edited.moveTo(middle)).forEach { zipper ->
                    val visited = mutableListOf<Int?>()
                    val mapped = zipper fmap {
                        visited.add(it)
                        it?.inc()
                    }

                    visited shouldBe values
                    mapped.index shouldBe zipper.index
                    mapped.toList() shouldBe values.map { it?.inc() }
                }
                edited.toList() shouldBe values
                positions[middle].toList() shouldBe values.take(middle) + List(values.size - middle) { -1 }
                original.toList() shouldBe List(values.size) { -1 }
            }
        }

        context("as Comonad") {
            val law = ComonadLaw(object : ListZipperComonad {})

            it("should satisfy laws") { samples.forEach { law.assertSatisfyingComonadLaw(it) } }
            it("should extract the focus") { z.extract() shouldBe 3 }
            it("should duplicate into every focus") {
                ListZipper.of(1, 2).duplicate() shouldBe ListZipper(listOf(), ListZipper.of(1, 2), listOf(ListZipper(listOf(1), 2, listOf())))
            }
            it("should duplicate into every focus across null elements") {
                val zipper = ListZipper<String?>(listOf("a", null), "b", listOf(null, "c"))
                val duplicated = zipper.duplicate()

                duplicated.index shouldBe zipper.index
                duplicated.toList().map { ListZipper.narrow(it) } shouldBe
                    (0 until zipper.size).map { zipper.moveTo(it) }
            }
            it("should retain the focus, index, and ordered sides of every duplicated position") {
                val elements = (0 until 32).toList()
                val middle = elements.size / 2
                val original = ListZipper(elements.take(middle), elements[middle], elements.drop(middle + 1))
                val duplicated = original.duplicate()

                duplicated.index shouldBe middle
                duplicated.focus shouldBe original
                duplicated.toList().map { ListZipper.narrow(it) }.forEachIndexed { index, position ->
                    position.index shouldBe index
                    position.size shouldBe elements.size
                    position.focus shouldBe elements[index]
                    position.lefts shouldBe elements.take(index)
                    position.rights shouldBe elements.drop(index + 1)
                }
            }
            it("should extend a large zipper with a constant-time callback") {
                val elements = (0 until 20_000).toList()
                val zipper = ListZipper.fromList(elements)!!.moveTo(elements.size / 2)
                val extended = zipper.extend { ListZipper.narrow(it).focus }

                extended shouldBe zipper
            }
            it("should extend with neighbourhood context") {
                val neighbourSum = { w: K1<ListZipper.T, Int> ->
                    val zipper = ListZipper.narrow(w)
                    (zipper.lefts.lastOrNull() ?: 0) + zipper.focus + (zipper.rights.firstOrNull() ?: 0)
                }
                z.extend(neighbourSum) shouldBe ListZipper(listOf(3, 6), 9, listOf(12, 9))
            }
        }

        context("as Foldable and Foldable1") {
            it("should satisfy foldable laws") { FoldableLaw(object : ListZipperFoldable {}).assertSatisfyingFoldableLaw(z) }
            it("should satisfy foldable1 laws") { Foldable1Law(object : ListZipperFoldable1 {}).assertSatisfyingFoldable1Law(z) { x, y -> x - y } }
            it("should read endpoints without materializing the zipper") {
                val foldable = object : ListZipperFoldable1 {
                    override fun <A> toList(v: K1<ListZipper.T, A>): List<A> =
                        error("Endpoint access should not call toList")
                }

                listOf(z.start(), z, z.end()).forEach { zipper ->
                    foldable.head(zipper) shouldBe 1
                    foldable.last(zipper) shouldBe 5
                }

                val singleton = ListZipper.of(42)
                foldable.head(singleton) shouldBe 42
                foldable.last(singleton) shouldBe 42
            }
            it("should preserve null endpoints at every focus position") {
                val foldable = object : ListZipperFoldable1 {}
                val zipper = ListZipper.of(null, 1, null)

                (0 until zipper.size).forEach { index ->
                    val position = zipper.moveTo(index)
                    foldable.head(position) shouldBe null
                    foldable.last(position) shouldBe null
                }

                val singleton = ListZipper.of<Int?>(null)
                foldable.head(singleton) shouldBe null
                foldable.last(singleton) shouldBe null
            }
            it("should fold in callback order at every focus position") {
                listOf(z.start(), z, z.end()).forEach { zipper ->
                    zipper.foldl(9) { acc, x -> acc * 10 + x } shouldBe 912345
                    zipper.foldr(9) { x, acc -> acc * 10 + x } shouldBe 954321
                }
            }
            it("should fold edited values in order while retaining earlier snapshots") {
                val size = 513
                val values = List(size) { index -> if (index % 2 == 0) null else index }
                val original = ListZipper.fromList(List<Int?>(size) { -1 })!!
                val positions = editPositions(original, values)
                val middle = size / 2
                val halfway = positions[middle]
                val edited = positions.last()

                fun assertFolds(zipper: ListZipper<Int?>, expected: List<Int?>) {
                    zipper.foldl(mutableListOf<Int?>()) { acc, value -> acc.apply { add(value) } } shouldBe expected
                    zipper.foldr(mutableListOf<Int?>()) { value, acc -> acc.apply { add(value) } } shouldBe expected.asReversed()
                }

                assertFolds(edited, values)
                assertFolds(edited.moveTo(middle), values)
                assertFolds(halfway, values.take(middle) + List(size - middle) { -1 })
                assertFolds(original, List(size) { -1 })
            }
            it("should fold without calling toList") {
                val foldable = object : ListZipperFoldable {
                    override fun <A> toList(v: K1<ListZipper.T, A>): List<A> =
                        error("Folding should not call toList")
                }

                foldable.foldl(9, { acc, x -> acc * 10 + x }, z) shouldBe 912345
                foldable.foldr(9, { x, acc -> acc * 10 + x }, z) shouldBe 954321
            }
            it("should combine elements in list order") {
                z.foldMap(SumMonoid::class.java) { SumMonoid(it) } shouldBe SumMonoid(15)
                z.reduceLeft { x, y -> x - y } shouldBe -13
                z.reduceMap(StringMonoid::class.java) { StringMonoid("$it") } shouldBe StringMonoid("12345")
            }
        }

        context("as Traversable and Traversable1") {
            val maybe = object : MaybeApplicative {}

            it("should satisfy traversable laws") { samples.forEach { TraversableLaw(object : ListZipperTraversable {}).assertSatisfyingTraversableLaw(it, positive) { x -> listKOf(x, -x) } } }
            it("should satisfy traversable1 laws") { samples.forEach { Traversable1Law(object : ListZipperTraversable1 {}).assertSatisfyingTraversable1Law(it, positive) { x -> listKOf(x, -x) } } }
            it("should traverse keeping the focus position") {
                z.traverse(maybe, positive) shouldBe Maybe.Just(z)
                z.set(-1).traverse1(maybe, positive) shouldBe Maybe.None()
            }
            it("should visit dense edits and the pending focus from right to left in both traversals") {
                val values = listOf(null, 1, 2, 3, null, 5, 6)
                val original = ListZipper.fromList(List<Int?>(values.size) { -1 })!!
                val edited = editPositions(original, values).last().moveTo(3).set(42)
                val visited = mutableListOf<Int?>()
                val visit = { value: Int? ->
                    visited.add(value)
                    Maybe.Just(value)
                }
                val expected = listOf(6, 5, null, 42, 2, 1, null)

                edited.traverse(maybe, visit) shouldBe Maybe.Just(edited)
                visited shouldBe expected
                visited.clear()
                edited.traverse1(maybe, visit) shouldBe Maybe.Just(edited)
                visited shouldBe expected
            }
            val zipper = ListZipper.of(1, 2, 3).moveTo(1)
            val io = object : IOMonad {}
            it("should reuse the traversed snapshot on the first move from each focus") {
                val values = listOf(1, null, 3)
                val expected = listOf(10, null, 30)
                val visit = { value: Int? -> IO { value?.times(10) } }
                values.indices.forEach { index ->
                    val input = ListZipper.fromList(values)!!.moveTo(index)
                    listOf(input.traverse(io, visit), input.traverse1(io, visit)).forEach { effect ->
                        val result = ListZipper.narrow(IO.narrow(effect).unsafeRun())
                        result.index shouldBe index
                        result.toList() shouldBe expected
                        val snapshot = checkNotNull(result.updatedElements())
                        val target = if (index == 0) 1 else index - 1
                        val moved = result.moveTo(target)
                        moved.index shouldBe target
                        moved.focus shouldBe expected[target]
                        (moved.updatedElements() === snapshot) shouldBe true
                    }
                }
            }
            val traversals: Map<String, ((Int) -> IO<Int>) -> K1<IO.T, K1<ListZipper.T, Int>>> = mapOf(
                "traverse" to { callback -> zipper.traverse(io, callback) },
                "traverse1" to { callback -> zipper.traverse1(io, callback) }
            )

            traversals.forEach { (name, traverse) ->
                it("$name should invoke callbacks right to left and run IO effects left to right") {
                    val callbacks = mutableListOf<Int>()
                    val effects = mutableListOf<Int>()
                    val combined = traverse { value ->
                        callbacks.add(value)
                        IO {
                            effects.add(value)
                            value * 10
                        }
                    }

                    callbacks shouldBe listOf(3, 2, 1)
                    effects shouldBe emptyList<Int>()

                    val result = ListZipper.narrow(IO.narrow(combined).unsafeRun())
                    effects shouldBe listOf(1, 2, 3)
                    result.toList() shouldBe listOf(10, 20, 30)
                    result.index shouldBe zipper.index
                }
            }
            it("should sequence effectful values while keeping the focus position") {
                val input = ListZipper.of(Maybe.Just(1), Maybe.Just(2)).end()
                Maybe.narrow(input.traverse(maybe) { it }) shouldBe Maybe.Just(ListZipper.of(1, 2).end())
            }
        }
    }
})
