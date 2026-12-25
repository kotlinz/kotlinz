package com.github.kotlinz.kotlinz.data.nonemptymap

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.identity.IdentityMonad
import com.github.kotlinz.kotlinz.data.ior.Ior
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.listk.ListKApplicative
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeApplicative
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoid.SumMonoid
import com.github.kotlinz.kotlinz.data.nonemptylist.nonEmptyListOf
import com.github.kotlinz.kotlinz.data.state.State
import com.github.kotlinz.kotlinz.data.state.StateMonad
import com.github.kotlinz.kotlinz.law.Foldable1Law
import com.github.kotlinz.kotlinz.law.FoldableLaw
import com.github.kotlinz.kotlinz.law.FunctorLaw
import com.github.kotlinz.kotlinz.law.SemialignLaw
import com.github.kotlinz.kotlinz.law.Traversable1Law
import com.github.kotlinz.kotlinz.law.TraversableLaw
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.util.IdentityHashMap

class NonEmptyMapTest : DescribeSpec({
    describe("NonEmptyMap") {
        val m = nonEmptyMapOf("a" to 1, "b" to 2, "c" to 3)
        val positive = { x: Int -> if (x > 0) Maybe.Just(x) else Maybe.None<Int>() }

        context("construction") {
            it("should protect a singleton through the exported map and keys") {
                val singleton = nonEmptyMapOf("a" to 1)
                val exportedMap = singleton.toMap() as MutableMap<String, Int>
                val exportedKeys = singleton.keys as MutableSet<String>
                shouldThrow<UnsupportedOperationException> { exportedMap.clear() }
                shouldThrow<UnsupportedOperationException> { exportedKeys.clear() }
                shouldThrow<UnsupportedOperationException> { exportedMap.entries.first().setValue(2) }
                singleton.size shouldBe 1
                singleton.head shouldBe ("a" to 1)
            }
            it("should export the map and keys in insertion order") {
                val ordered = nonEmptyMapOf("b" to 2, "a" to 1)
                ordered.toMap().toList() shouldBe listOf("b" to 2, "a" to 1)
                ordered.keys.toList() shouldBe listOf("b", "a")
            }
            it("should keep insertion order and expose entries") {
                m.head shouldBe ("a" to 1)
                m.size shouldBe 3
                m.keys shouldBe setOf("a", "b", "c")
                m.values shouldBe nonEmptyListOf(1, 2, 3)
                m["b"] shouldBe 2
                m["z"] shouldBe null
                m.containsKey("c").shouldBeTrue()
            }
            it("should convert from a Map") {
                NonEmptyMap.fromMap(mapOf("x" to 1)) shouldBe nonEmptyMapOf("x" to 1)
                m.toMap() shouldBe mapOf("a" to 1, "b" to 2, "c" to 3)
            }
            it("should snapshot a map in iteration order") {
                val source = linkedMapOf("b" to 2, "a" to 1)
                val snapshot = checkNotNull(NonEmptyMap.fromMap(source))
                source.clear()
                snapshot.toMap().toList() shouldBe listOf("b" to 2, "a" to 1)
            }
            it("should return null for an empty map") {
                val source = emptyMap<String, Int>()
                NonEmptyMap.fromMap(source) shouldBe null
                source.toNonEmptyMapOrNull() shouldBe null
            }
            it("should return null when the source is cleared just before iteration") {
                val backing = mutableMapOf("a" to 1)
                val source = object : Map<String, Int> by backing {
                    override val entries: Set<Map.Entry<String, Int>> get() = backing.apply { clear() }.entries
                }
                NonEmptyMap.fromMap(source) shouldBe null
            }
            it("should reject distinct identity keys that compare equal") {
                val source = IdentityHashMap<String, Int?>()
                repeat(2) { source[String(charArrayOf('x'))] = null }
                source.size shouldBe 2
                shouldThrow<IllegalArgumentException> { NonEmptyMap.fromMap(source) }
                shouldThrow<IllegalArgumentException> { source.toNonEmptyMapOrNull() }
            }
            it("should snapshot an identity map without key collisions") {
                val source = IdentityHashMap<String, Int>()
                source["a"] = 1
                source["b"] = 2
                val snapshot = checkNotNull(source.toNonEmptyMapOrNull())
                source.clear()
                snapshot.toMap() shouldBe mapOf("a" to 1, "b" to 2)
            }
            it("should add entries") { (nonEmptyMapOf("a" to 1) + ("a" to 5)) shouldBe nonEmptyMapOf("a" to 5) }
        }

        context("as Functor, Foldable and Foldable1") {
            it("should satisfy functor laws") { FunctorLaw(object : NonEmptyMapFunctor<String> {}).assertSatisfyingFunctorLaw(m, { it + 1 }, { it * 2 }) }
            it("should satisfy foldable laws") { FoldableLaw(object : NonEmptyMapFoldable<String> {}).assertSatisfyingFoldableLaw(m) }
            it("should satisfy foldable1 laws") { Foldable1Law(object : NonEmptyMapFoldable1<String> {}).assertSatisfyingFoldable1Law(m) { x, y -> x - y } }
            it("should map and fold the values") {
                (m fmap { it * 10 }) shouldBe nonEmptyMapOf("a" to 10, "b" to 20, "c" to 30)
                m.foldl("") { acc, x -> acc + x } shouldBe "123"
                m.foldr("") { x, acc -> acc + x } shouldBe "321"
                m.foldMap(SumMonoid::class.java) { SumMonoid(it) } shouldBe SumMonoid(6)
                m.reduceLeft { x, y -> x - y } shouldBe -4
                m.reduceMap(StringMonoid::class.java) { StringMonoid("$it") } shouldBe StringMonoid("123")
            }
            it("should fold values in insertion order") {
                val map = nonEmptyMapOf("c" to "z", "a" to "x", "b" to "y", "d" to "x")

                map.foldl("start:") { acc, value -> acc + value } shouldBe "start:zxyx"
                map.foldMap(StringMonoid::class.java) { StringMonoid(it) } shouldBe StringMonoid("zxyx")
            }
        }

        context("as Traversable and Traversable1") {
            val maybe = object : MaybeApplicative {}

            it("should satisfy traversable laws") { TraversableLaw(object : NonEmptyMapTraversable<String> {}).assertSatisfyingTraversableLaw(m, positive) { listKOf(it, -it) } }
            it("should satisfy traversable1 laws") { Traversable1Law(object : NonEmptyMapTraversable1<String> {}).assertSatisfyingTraversable1Law(m, positive) { listKOf(it, -it) } }
            it("should traverse the values") {
                m.traverse(maybe, positive) shouldBe Maybe.Just(m)
                (m + ("d" to -1)).traverse1(maybe, positive) shouldBe Maybe.None()
            }
            it("should sequence effectful values while keeping their keys") {
                val input = nonEmptyMapOf<String, K1<Maybe.T, Int>>("a" to Maybe.Just(1), "b" to Maybe.Just(2))
                val expected = Maybe.Just(nonEmptyMapOf("a" to 1, "b" to 2))
                Maybe.narrow(input.traverse(maybe) { it }) shouldBe expected
                Maybe.narrow(NonEmptyMap.sequence1(maybe, input)) shouldBe expected
            }
            it("should preserve insertion order in large Identity results") {
                val identity = object : IdentityMonad {}
                val entries = (4096 downTo 1).associateWith { it * 2 }
                val input = requireNotNull(NonEmptyMap.fromMap(entries))
                val expected = entries.map { (key, value) -> key to -value }
                listOf(input.traverse(identity) { Identity(-it) }, input.traverse1(identity) { Identity(-it) })
                    .forEach { NonEmptyMap.narrow(Identity.narrow(it).value).toMap().toList() shouldBe expected }
            }
            it("should run effects in insertion order") {
                val state = object : StateMonad<List<Int>> {}
                val input = nonEmptyMapOf("c" to 3, "a" to 1, "b" to 2)
                val effect = { value: Int -> State { seen: List<Int> -> (value * 10) to (seen + value) } }
                listOf(input.traverse(state, effect), input.traverse1(state, effect)).forEach { traversal ->
                    val (result, seen) = State.narrow(traversal).run(emptyList())
                    seen shouldBe listOf(3, 1, 2)
                    NonEmptyMap.narrow(result).toMap().toList() shouldBe listOf("c" to 30, "a" to 10, "b" to 20)
                }
            }
            it("should keep each applicative branch independent") {
                val list = object : ListKApplicative {}
                val input = nonEmptyMapOf("b" to 2, "a" to 1)
                val choices = { value: Int -> listKOf(value, -value) }
                val expected = listOf(2 to 1, 2 to -1, -2 to 1, -2 to -1)
                    .map { (b, a) -> listOf("b" to b, "a" to a) }
                listOf(input.traverse(list, choices), input.traverse1(list, choices)).forEach { traversal ->
                    ListK.narrow(traversal).value.map { NonEmptyMap.narrow(it).toMap().toList() } shouldBe expected
                }
            }
        }

        context("as Semialign") {
            val n = nonEmptyMapOf("b" to 20, "d" to 40)
            val o = nonEmptyMapOf("a" to 100, "e" to 500)

            it("should satisfy laws") { SemialignLaw(object : NonEmptyMapSemialign<String> {}).assertSatisfyingSemialignLaw(m, n, o, { it + 1 }, { it * 2 }) }
            it("should align by key") {
                (nonEmptyMapOf("a" to 1, "b" to 2) align nonEmptyMapOf("b" to "x", "c" to "y")) shouldBe
                        nonEmptyMapOf("a" to Ior.left(1), "b" to Ior.both(2, "x"), "c" to Ior.right("y"))
            }
        }

        context("as Semigroup") {
            val a = nonEmptyMapOf("a" to StringMonoid("1"), "b" to StringMonoid("2"))
            val b = nonEmptyMapOf("b" to StringMonoid("3"))
            val c = nonEmptyMapOf("b" to StringMonoid("4"), "c" to StringMonoid("5"))
            val semigroup = NonEmptyMap.semigroup<String, StringMonoid>(StringMonoid::class.java)

            it("should be associative") { semigroup.combine(semigroup.combine(a, b), c) shouldBe semigroup.combine(a, semigroup.combine(b, c)) }
            it("should combine shared values") {
                semigroup.combine(a, b) shouldBe nonEmptyMapOf("a" to StringMonoid("1"), "b" to StringMonoid("23"))
                m.union(nonEmptyMapOf("c" to 10, "d" to 4)) { x, y -> x + y } shouldBe nonEmptyMapOf("a" to 1, "b" to 2, "c" to 13, "d" to 4)
            }
        }

        context("equality") {
            it("should implement equals, hashCode and toString") {
                nonEmptyMapOf("a" to 1) shouldBe nonEmptyMapOf("a" to 1)
                nonEmptyMapOf("a" to 1) shouldNotBe nonEmptyMapOf("a" to 2)
                nonEmptyMapOf("a" to 1).hashCode() shouldBe mapOf("a" to 1).hashCode()
                m.toString() shouldBe "NonEmptyMap(a=1, b=2, c=3)"
            }
        }
    }
})
