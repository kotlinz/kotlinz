package com.github.kotlinz.kotlinz.data.listk

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.law.MonadLaw
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import java.lang.reflect.Modifier

class ListKTest : DescribeSpec({
    describe("ListK") {
        it("should store only the payload on ListK values") {
            ListK::class.java.declaredFields
                .filterNot { Modifier.isStatic(it.modifiers) }
                .map { it.name }
                .toSet() shouldBe setOf("value")
        }

        it("should accept Just as a K1 element when constructing a ListK") {
            val direct: K1<Maybe.T, Int> = Maybe.Just(1)
            val values = listKOf<K1<Maybe.T, Int>>(Maybe.Just(1))

            values.value.single() shouldBe direct
        }

        context("as a read-only snapshot") {
            val constructors: Map<String, (List<Int?>) -> ListK<Int?>> = mapOf(
                "construction" to { ListK(value = it) },
                "conversion" to { it.toListK() },
                "copy" to { ListK.empty<Int?>().copy(value = it) },
            )

            constructors.forEach { (name, wrap) ->
                it("should preserve contents and hash lookups after $name") {
                    val source = mutableListOf(1, null, 1)
                    val wrapped = wrap(source)
                    val keys = hashSetOf(wrapped)
                    val hash = wrapped.hashCode()
                    source.clear()

                    val (value) = wrapped
                    value shouldBe listOf(1, null, 1)
                    wrapped shouldBe listKOf(1, null, 1)
                    wrapped.hashCode() shouldBe hash
                    keys.contains(wrapped) shouldBe true
                    wrapped.copy() shouldBe wrapped
                }
            }

            it("should reject mutations through value") {
                val wrapped = listKOf(1, 2)
                val value = wrapped.value as MutableList<Int>

                shouldThrow<UnsupportedOperationException> { value[0] = 3 }
                shouldThrow<UnsupportedOperationException> { value.subList(0, 1).clear() }
                wrapped shouldBe listKOf(1, 2)
            }
        }

        context("as Monad") {
            val law = MonadLaw(object : ListKMonad {})

            context("with Int.MAX_VALUE") {
                it("should satisfy laws") { law.assertSatisfyingMonadLaw(Int.MAX_VALUE) }
            }

            context("with Int.MIN_VALUE") {
                it("should satisfy laws") { law.assertSatisfyingMonadLaw(Int.MIN_VALUE) }
            }

            context("with String") {
                it("should satisfy laws") { law.assertSatisfyingMonadLaw("Monad Law") }
            }

            it("should map nullable values once in order and return a read-only result") {
                val visited = mutableListOf<Int?>()
                val result = listKOf(2, null, 1) fmap {
                    visited.add(it)
                    it?.times(2)
                }

                visited shouldBe listOf(2, null, 1)
                result shouldBe listKOf(4, null, 2)
                shouldThrow<UnsupportedOperationException> { (result.value as MutableList<Int?>).clear() }
            }

            it("should bind each input once in order and preserve the order of branch elements") {
                val visited = mutableListOf<Int>()
                val result = listKOf(3, 2, 1, 4) bind {
                    visited.add(it)
                    if (it % 2 == 0) ListK.empty() else listKOf(it, it * 10)
                }

                visited shouldBe listOf(3, 2, 1, 4)
                result shouldBe listKOf(3, 30, 1, 10)
                shouldThrow<UnsupportedOperationException> { (result.value as MutableList<Int>).clear() }
            }

            it("should bind to an empty list when every branch is empty") {
                val inputs = (0 until 1_000).toList()
                val visited = mutableListOf<Int>()
                val result = ListK(inputs) bind {
                    visited.add(it)
                    ListK.empty<Int>()
                }

                visited shouldBe inputs
                result shouldBe ListK.empty<Int>()
            }

            it("should apply functions in function-major order and return a read-only result") {
                val calls = mutableListOf<Pair<String, Int>>()
                val functions = listKOf<(Int) -> Int>(
                    { value ->
                        calls.add("increment" to value)
                        value + 1
                    },
                    { value ->
                        calls.add("double" to value)
                        value * 2
                    },
                )

                val result = listKOf(1, 2) ap functions

                calls shouldBe listOf("increment" to 1, "increment" to 2, "double" to 1, "double" to 2)
                result shouldBe listKOf(2, 3, 2, 4)
                shouldThrow<UnsupportedOperationException> { (result.value as MutableList<Int>).clear() }
            }

            it("should preserve nullable results in the product") {
                val functions = listKOf<(Int) -> Int?>({ null }, { it })

                (listKOf(1, 2) ap functions) shouldBe listKOf(null, null, 1, 2)
            }

            it("should return before narrowing the functions when values are empty") {
                val functions = object : K1<ListK.T, (Int) -> Int> {}

                (ListK.empty<Int>() ap functions) shouldBe ListK.empty<Int>()
            }

            it("should return an empty product without invoking callbacks when either operand is empty") {
                val functions = listKOf<(Int) -> Int>({ error("Unexpected callback") })

                (ListK.empty<Int>() ap functions) shouldBe ListK.empty<Int>()
                (listKOf(1, 2) ap ListK.empty<(Int) -> Int>()) shouldBe ListK.empty<Int>()
            }
        }

        context("as MonadPlus") {
            it("should concatenate lists") {
                listKOf(1, 2) mplus listKOf(3) shouldBe listKOf(1, 2, 3)
            }

            it("should treat mzero as identity") {
                listKOf(1) mplus ListK.mzero() shouldBe listKOf(1)
            }
        }

        context("as MonadZip") {
            it("should zip lists") {
                listKOf(1, 2, 3) mzip listKOf("a", "b") shouldBe listKOf(Pair(1, "a"), Pair(2, "b"))
            }

            it("should unzip lists") {
                ListK.munzip(listKOf(Pair(1, "a"), Pair(2, "b"))) shouldBe Pair(listKOf(1, 2), listKOf("a", "b"))
            }
        }
    }
})
