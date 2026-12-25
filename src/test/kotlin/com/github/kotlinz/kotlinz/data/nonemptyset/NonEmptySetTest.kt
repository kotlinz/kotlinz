package com.github.kotlinz.kotlinz.data.nonemptyset

import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoid.SumMonoid
import com.github.kotlinz.kotlinz.data.nonemptylist.nonEmptyListOf
import com.github.kotlinz.kotlinz.law.Foldable1Law
import com.github.kotlinz.kotlinz.law.FoldableLaw
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.util.Collections
import java.util.IdentityHashMap

class NonEmptySetTest : DescribeSpec({
    describe("NonEmptySet") {
        val s = nonEmptySetOf(1, 2, 2, 3)

        context("construction") {
            it("should protect a singleton through the exported set and iterator") {
                val singleton = nonEmptySetOf(1)
                val exportedSet = singleton.toSet() as MutableSet<Int>
                val iterator = singleton.iterator() as MutableIterator<Int>
                shouldThrow<UnsupportedOperationException> { exportedSet.clear() }
                iterator.next() shouldBe 1
                shouldThrow<UnsupportedOperationException> { iterator.remove() }
                singleton.size shouldBe 1
                singleton.head shouldBe 1
            }
            it("should drop duplicates and keep insertion order") {
                val ordered = nonEmptySetOf(3, 1, 1, 2)
                ordered.toSet().toList() shouldBe listOf(3, 1, 2)
                ordered.toList() shouldBe listOf(3, 1, 2)
                ordered.head shouldBe 3
                ordered.size shouldBe 3
            }
            it("should convert from a Set") {
                NonEmptySet.fromSet(setOf(3, 1)) shouldBe nonEmptySetOf(3, 1)
                NonEmptySet.fromSet(emptySet<Int>()) shouldBe null
                setOf(1).toNonEmptySetOrNull() shouldBe nonEmptySetOf(1)
                emptySet<Int>().toNonEmptySetOrNull() shouldBe null
            }
            it("should return null when the source is cleared just before iteration") {
                val backing = mutableSetOf(1)
                val source = object : Set<Int> by backing {
                    override fun iterator(): Iterator<Int> = backing.apply { clear() }.iterator()
                }
                NonEmptySet.fromSet(source) shouldBe null
            }
            it("should reject equal elements held separately by an identity set") {
                val source = Collections.newSetFromMap(IdentityHashMap<String, Boolean>())
                repeat(2) { source.add(String(charArrayOf('x'))) }
                source.size shouldBe 2

                shouldThrow<IllegalArgumentException> { NonEmptySet.fromSet(source) }
                shouldThrow<IllegalArgumentException> { source.toNonEmptySetOrNull() }
            }
            it("should preserve iteration order independently of later changes to an identity set") {
                val source = Collections.newSetFromMap(IdentityHashMap<String, Boolean>())
                source.addAll(listOf("x", "y"))
                val expected = source.toList()
                val converted = NonEmptySet.fromSet(source)
                val extended = source.toNonEmptySetOrNull()

                source.clear()
                converted?.toList() shouldBe expected
                extended?.toList() shouldBe expected
            }
            it("should convert from and to NonEmptyList") {
                nonEmptyListOf(2, 1, 2).toNonEmptySet() shouldBe nonEmptySetOf(2, 1)
                s.toNonEmptyList() shouldBe nonEmptyListOf(1, 2, 3)
            }
        }

        context("as Semigroup") {
            val a = nonEmptySetOf(1, 2)
            val b = nonEmptySetOf(2, 3)
            val c = nonEmptySetOf(4)
            val semigroup = NonEmptySet.semigroup<Int>()

            it("should be associative") { semigroup.combine(semigroup.combine(a, b), c) shouldBe semigroup.combine(a, semigroup.combine(b, c)) }
            it("should union sets") {
                (a + b) shouldBe nonEmptySetOf(1, 2, 3)
                (a + 5) shouldBe nonEmptySetOf(1, 2, 5)
                a.plusAll(listOf(3, 1)) shouldBe nonEmptySetOf(1, 2, 3)
            }
        }

        context("as Foldable and Foldable1") {
            it("should satisfy foldable laws") { FoldableLaw(object : NonEmptySetFoldable {}).assertSatisfyingFoldableLaw(s) }
            it("should satisfy foldable1 laws") { Foldable1Law(object : NonEmptySetFoldable1 {}).assertSatisfyingFoldable1Law(s) { x, y -> x - y } }
            it("should fold and reduce") {
                s.foldl("") { acc, x -> acc + x } shouldBe "123"
                s.foldr("") { x, acc -> acc + x } shouldBe "321"
                s.foldMap(SumMonoid::class.java) { SumMonoid(it) } shouldBe SumMonoid(6)
                s.reduceLeft { x, y -> x - y } shouldBe -4
                s.reduceRight { x, y -> x - y } shouldBe 2
                s.reduceMap(StringMonoid::class.java) { StringMonoid("$it") } shouldBe StringMonoid("123")
            }
        }

        context("helpers") {
            it("should map and check membership") {
                s.map { it % 2 } shouldBe nonEmptySetOf(1, 0)
                (2 in s).shouldBeTrue()
                (5 in s).shouldBeFalse()
            }
            it("should implement equals, hashCode and toString") {
                nonEmptySetOf(1, 2) shouldBe nonEmptySetOf(1, 2)
                nonEmptySetOf(1, 2) shouldNotBe nonEmptySetOf(1)
                nonEmptySetOf(1, 2).hashCode() shouldBe setOf(1, 2).hashCode()
                s.toString() shouldBe "NonEmptySet(1, 2, 3)"
            }
        }
    }
})
