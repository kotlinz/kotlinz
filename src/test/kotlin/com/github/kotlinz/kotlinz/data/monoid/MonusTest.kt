package com.github.kotlinz.kotlinz.data.monoid

import com.github.kotlinz.kotlinz.law.MonusLaw
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.group.Monus
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import java.util.IdentityHashMap

class MonusTest : DescribeSpec({
    describe("Natural Monoid") {
        val clazz = NaturalMonoid::class.java
        it("should satisfy laws") {
            MonusLaw(clazz).assertSatisfyingMonusLaw(5L.toNaturalMonoid(), 3L.toNaturalMonoid(), 0L.toNaturalMonoid())
            MonusLaw(clazz).assertSatisfyingMonusLaw(1L.toNaturalMonoid(), 7L.toNaturalMonoid(), 4L.toNaturalMonoid())
        }
        it("should truncate subtraction at zero") {
            Monus.monus(clazz, 5L.toNaturalMonoid(), 3L.toNaturalMonoid()) shouldBe 2L.toNaturalMonoid()
            Monus.monus(clazz, 3L.toNaturalMonoid(), 5L.toNaturalMonoid()) shouldBe 0L.toNaturalMonoid()
        }
        it("should add values") { Monoid.op(clazz, 2L.toNaturalMonoid(), 3L.toNaturalMonoid()) shouldBe 5L.toNaturalMonoid() }
        it("should reject negative values") { shouldThrow<IllegalArgumentException> { (-1L).toNaturalMonoid() } }
        it("should reject overflow") {
            shouldThrow<ArithmeticException> { Monoid.op(clazz, Long.MAX_VALUE.toNaturalMonoid(), 1L.toNaturalMonoid()) }
        }
    }

    describe("Multiset Monoid") {
        val clazz = MultisetMonoid::class.java as Class<MultisetMonoid<String>>
        val aab = listOf("a", "a", "b").toMultisetMonoid()
        val ac = listOf("a", "c").toMultisetMonoid()
        it("should satisfy laws") {
            MonusLaw(clazz).assertSatisfyingMonusLaw(aab, ac, listOf<String>().toMultisetMonoid())
            MonusLaw(clazz).assertSatisfyingMonusLaw(aab, listOf("b", "b").toMultisetMonoid(), ac)
        }
        it("should add multiplicities") { Monoid.op(clazz, aab, ac) shouldBe listOf("a", "a", "a", "b", "c").toMultisetMonoid() }
        it("should add multiplicities up to Int.MAX_VALUE per element") {
            val nearLimit = MultisetMonoid(mapOf("a" to Int.MAX_VALUE - 1))
            Monoid.op(clazz, nearLimit, ac) shouldBe MultisetMonoid(mapOf("a" to Int.MAX_VALUE, "c" to 1))
        }
        it("should throw when a multiplicity exceeds Int.MAX_VALUE by one") {
            val atLimit = MultisetMonoid(mapOf("a" to Int.MAX_VALUE))
            shouldThrow<ArithmeticException> { Monoid.op(clazz, atLimit, ac) }
        }
        it("should subtract multiplicities and drop missing elements") {
            Monus.monus(clazz, aab, ac) shouldBe listOf("a", "b").toMultisetMonoid()
            Monus.monus(clazz, ac, aab) shouldBe listOf("c").toMultisetMonoid()
            Monus.monus(clazz, aab, ac).count("c") shouldBe 0
        }
        it("should reject equal identity keys before validating counts in either order") {
            val source = IdentityHashMap<String, Int>().apply {
                repeat(2) { put(String("private-key".toCharArray()), 1) }
            }
            val (first, second) = source.keys.toList()
            listOf(1 to 2, 0 to 2, 2 to 0, -1 to 2, 2 to -1).forEach { (left, right) ->
                source[first] = left
                source[second] = right

                val message = "MultisetMonoid requires distinct keys"
                shouldThrow<IllegalArgumentException> { MultisetMonoid(source) }.message shouldBe message
                shouldThrow<IllegalArgumentException> { aab.copy(source) }.message shouldBe message
            }
        }
        listOf(0, -1).forEach { count ->
            it("should reject a count of $count without exposing keys") {
                val error = shouldThrow<IllegalArgumentException> {
                    MultisetMonoid(mapOf("valid-key" to 1, "invalid-key" to count))
                }
                error.message shouldBe "MultisetMonoid requires positive counts"
            }
        }
        it("should preserve counts and monoid operations after the source map changes") {
            val source = mutableMapOf("a" to 2, "b" to 1)
            val multiset = MultisetMonoid(counts = source)
            val originalHash = multiset.hashCode()

            source["a"] = -1
            source.remove("b")
            source["c"] = 3

            multiset.counts shouldBe mapOf("a" to 2, "b" to 1)
            multiset.count("a") shouldBe 2
            multiset shouldBe aab
            multiset.hashCode() shouldBe originalHash
            multiset.op(multiset, multiset.mzero()) shouldBe aab
            multiset.monus(multiset, ac) shouldBe listOf("a", "b").toMultisetMonoid()
        }
        it("should prevent mutation through the exposed map and its entries") {
            val multiset = listOf("a", "b").toMultisetMonoid()
            val (counts) = multiset
            val mutableCounts = counts as MutableMap<String, Int>

            shouldThrow<UnsupportedOperationException> { mutableCounts["a"] = -1 }
            shouldThrow<UnsupportedOperationException> { mutableCounts.entries.first().setValue(-1) }
            multiset.counts shouldBe mapOf("a" to 1, "b" to 1)
        }
        it("should snapshot and validate replacement counts when copying") {
            val source = mutableMapOf("a" to 1, "c" to 1)
            val copy = aab.copy(counts = source)
            source.clear()

            copy shouldBe ac
            aab.copy() shouldBe aab
            shouldThrow<UnsupportedOperationException> { (copy.counts as MutableMap<String, Int>).clear() }
            shouldThrow<IllegalArgumentException> { aab.copy(counts = mapOf("a" to -1)) }
        }
    }

    describe("Set Monoid") {
        val clazz = SetMonoid::class.java as Class<SetMonoid<Int>>
        it("should satisfy laws") {
            MonusLaw(clazz).assertSatisfyingMonusLaw(setOf(1, 2).toSetMonoid(), setOf(2, 3).toSetMonoid(), setOf(3).toSetMonoid())
        }
        it("should use set difference") {
            Monus.monus(clazz, setOf(1, 2).toSetMonoid(), setOf(2, 3).toSetMonoid()) shouldBe setOf(1).toSetMonoid()
        }
    }
})
