package com.github.kotlinz.kotlinz.data.nonemptylist

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.law.MonadLaw
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.LinkedList
import java.util.concurrent.CopyOnWriteArrayList

class NonEmptyListTest : DescribeSpec({
    describe("NonEmptyList") {
        it("should store only the payload on NonEmptyList values") {
            NonEmptyList::class.java.declaredFields
                .filterNot { Modifier.isStatic(it.modifiers) }
                .map { it.name }
                .toSet() shouldBe setOf("head", "tail")
        }

        it("should preserve a null head when converting from a list") {
            NonEmptyList.fromList(listOf<String?>(null, "x")) shouldBe nonEmptyListOf(null, "x")
            NonEmptyList.fromList(emptyList<String?>()) shouldBe null
        }

        it("should keep the head and tail together when the source loses its first element") {
            val source = object : CopyOnWriteArrayList<Int>(listOf(1, 2, 3)) {
                override fun get(index: Int): Int = super.get(index).also { if (index == 0) removeAt(0) }
                override fun toArray(): Array<Any?> = super.toArray().also { removeAt(0) }
            }

            NonEmptyList.fromList(source) shouldBe nonEmptyListOf(1, 2, 3)
            source.size shouldBe 2
        }

        it("should snapshot the constructor tail and preserve hash-map lookup") {
            val tail = mutableListOf(2, 3)
            val list = NonEmptyList(head = 1, tail = tail)
            val hash = list.hashCode()
            val entries = hashMapOf(list to "value")

            tail[0] = 20
            list.toList() shouldBe listOf(1, 2, 3)
            list.hashCode() shouldBe hash

            tail.clear()
            list.toList() shouldBe listOf(1, 2, 3)
            list.hashCode() shouldBe hash
            entries[list] shouldBe "value"
            entries[nonEmptyListOf(1, 2, 3)] shouldBe "value"
        }

        it("should share the immutable tail when copying only the head") {
            val original = nonEmptyListOf(1, 2, 3)
            val copy = original.copy(head = 0)

            copy.head shouldBe 0
            (copy.tail === original.tail) shouldBe true
            (copy.copy(tail = copy.tail).tail === original.tail) shouldBe true
        }

        it("should snapshot a replacement tail supplied to copy") {
            val tail = mutableListOf<String?>(null, "last")
            val original = nonEmptyListOf<String?>("head", "original")
            val copy = original.copy(tail = tail)
            val hash = copy.hashCode()
            val entries = hashMapOf(copy to "value")

            tail[0] = "changed"
            copy.toList() shouldBe listOf("head", null, "last")
            copy.hashCode() shouldBe hash

            tail.clear()
            val (head, copiedTail) = copy
            head shouldBe "head"
            copiedTail shouldBe listOf(null, "last")
            copy.hashCode() shouldBe hash
            entries[copy] shouldBe "value"
            original.toList() shouldBe listOf("head", "original")
            copy.copy() shouldBe copy
        }

        context("as Applicative") {
            it("should handle a singleton on either or both sides") {
                val increment = nonEmptyListOf<(Int) -> Int>({ it + 1 })

                (nonEmptyListOf(1) ap increment) shouldBe nonEmptyListOf(2)
                (nonEmptyListOf(1, 2) ap increment) shouldBe nonEmptyListOf(2, 3)
                (nonEmptyListOf(1) ap nonEmptyListOf<(Int) -> Int>({ it + 1 }, { -it })) shouldBe nonEmptyListOf(2, -1)
            }

            it("should invoke each function once per value in function order") {
                val calls = mutableListOf<String>()
                fun record(name: String): (Int) -> String = { value -> "$name$value".also { calls.add(it) } }
                val functions = nonEmptyListOf(record("a"), record("b"), record("c"))
                val expected = listOf("a1", "a2", "a3", "b1", "b2", "b3", "c1", "c2", "c3")

                (nonEmptyListOf(1, 2, 3) ap functions).toList() shouldBe expected
                calls shouldBe expected
            }

            it("should preserve null results and keep the product tail read-only") {
                val functions = nonEmptyListOf<(Int) -> Int?>({ it.takeUnless { it == 1 } }, { null })
                val result = nonEmptyListOf(1, 2) ap functions

                shouldThrow<UnsupportedOperationException> { (result.tail as MutableList<Int?>)[0] = 3 }
                result shouldBe nonEmptyListOf(null, 2, null, null)
            }
        }

        context("as Monad") {
            val law = MonadLaw(object : NonEmptyListMonad {})

            context("with Int.MAX_VALUE") {
                it("should satisfy laws") { law.assertSatisfyingMonadLaw(Int.MAX_VALUE) }
            }

            context("with Int.MIN_VALUE") {
                it("should satisfy laws") { law.assertSatisfyingMonadLaw(Int.MIN_VALUE) }
            }

            context("with String") {
                it("should satisfy laws") { law.assertSatisfyingMonadLaw("Monad Law") }
            }

            it("should join inner lists in order") {
                val lists = nonEmptyListOf<K1<NonEmptyList.T, Int>>(
                    nonEmptyListOf(1, 2), nonEmptyListOf(3), nonEmptyListOf(4, 5, 6)
                )

                NonEmptyList.join(lists) shouldBe nonEmptyListOf(1, 2, 3, 4, 5, 6)
            }

            it("should bind once per element in order and flatten mixed inner lists") {
                val calls = mutableListOf<Int>()
                val result = nonEmptyListOf(1, 2, 3) bind {
                    calls.add(it)
                    if (it == 2) NonEmptyList.pure(it) else nonEmptyListOf(it, it * 10, it * 100)
                }

                calls shouldBe listOf(1, 2, 3)
                result shouldBe nonEmptyListOf(1, 10, 100, 2, 3, 30, 300)
                shouldThrow<UnsupportedOperationException> { (result.tail as MutableList<Int>).clear() }
            }

            it("should return the callback result directly for a singleton input") {
                val inner = nonEmptyListOf(1, 2)
                val calls = mutableListOf<Int>()
                val result = NonEmptyList.pure(1) bind {
                    calls.add(it)
                    inner
                }

                calls shouldBe listOf(1)
                (result === inner) shouldBe true
            }
        }

        context("as Comonad") {
            it("should extract head") {
                nonEmptyListOf(1, 2, 3).extract() shouldBe 1
            }

            it("should duplicate a singleton as its only suffix") {
                val list = nonEmptyListOf(1)

                list.duplicate().toList() shouldBe listOf(list)
            }

            it("should keep later suffixes in order and independent of the original mutable tail") {
                val tail = LinkedList(listOf(2, 3, 4))
                val list = NonEmptyList(1, tail)
                val suffixes = list.duplicate()

                tail[1] = 30
                tail.add(5)

                (suffixes.head === list) shouldBe true
                NonEmptyList.narrow(suffixes.head).toList() shouldBe listOf(1, 2, 3, 4)
                suffixes.tail.map { NonEmptyList.narrow(it).toList() } shouldBe
                    listOf(listOf(2, 3, 4), listOf(3, 4), listOf(4))
            }

            it("should extend over suffixes") {
                val sums = nonEmptyListOf(1, 2, 3).extend { NonEmptyList.narrow(it).toList().sum() }
                sums shouldBe nonEmptyListOf(6, 5, 3)
            }

            it("should allow Java list mutations on one suffix without affecting other suffixes") {
                val original = nonEmptyListOf(1, 2, 3, 4, 5, 6)
                val suffixes = original.duplicate().tail.map { NonEmptyList.narrow(it) }
                val tail = suffixes[0].tail as MutableList<Int>
                val view = tail.subList(1, 3)

                Collections.swap(view, 0, 1)
                view shouldBe listOf(5, 4)
                view.clear()
                val iterator = tail.listIterator()
                iterator.next() shouldBe 3
                iterator.remove()
                iterator.add(7)

                tail shouldBe listOf(7, 6)
                suffixes[1].toList() shouldBe listOf(3, 4, 5, 6)
                original.toList() shouldBe listOf(1, 2, 3, 4, 5, 6)
            }

            it("should isolate head-only copies from later suffix mutations") {
                val suffix = NonEmptyList.narrow(nonEmptyListOf(1, 2, 3, 4).duplicate().tail.first())
                val copy = suffix.copy(head = 0)
                val tail = suffix.tail as MutableList<Int>

                tail[0] = 5
                suffix.toList() shouldBe listOf(2, 5, 4)
                copy.toList() shouldBe listOf(0, 3, 4)
                shouldThrow<UnsupportedOperationException> { (copy.tail as MutableList<Int>).clear() }
            }

            it("should serialize only the current suffix tail as an ArrayList") {
                val original = nonEmptyListOf<Any>(1, Any(), 3, 4)
                val suffix = NonEmptyList.narrow(original.duplicate().tail.first())
                val tail = suffix.tail as MutableList<Any>

                roundTrip(tail) shouldBe arrayListOf(3, 4)

                tail[0] = 7
                val restored = roundTrip(tail)
                (restored is ArrayList<*>) shouldBe true
                restored shouldBe arrayListOf(7, 4)
            }

            it("should keep singleton suffix tails unmodifiable") {
                val suffix = NonEmptyList.narrow(nonEmptyListOf(1, 2, 3).duplicate().tail.first())

                shouldThrow<UnsupportedOperationException> { Collections.fill(suffix.tail as MutableList<Int>, 4) }
            }

            it("should snapshot later suffixes before invoking the callback") {
                val tail = mutableListOf(2, 3, 4)
                val list = NonEmptyList(1, tail)
                val heads = list.extend {
                    val head = NonEmptyList.narrow(it).head
                    if (head == 1) tail.clear()
                    head
                }

                heads shouldBe nonEmptyListOf(1, 2, 3, 4)
            }
        }
    }
})

private fun roundTrip(value: Any): Any {
    val bytes = ByteArrayOutputStream()
    ObjectOutputStream(bytes).use { it.writeObject(value) }
    return ObjectInputStream(ByteArrayInputStream(bytes.toByteArray())).use { it.readObject() }
}
