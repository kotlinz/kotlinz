package com.github.kotlinz.kotlinz.data.either

import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeApplicative
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoid.toStringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.law.FilterableLaw
import com.github.kotlinz.kotlinz.law.WitherableLaw
import com.github.kotlinz.kotlinz.type.group.Monoid
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class EitherFilterableTest : DescribeSpec({
    describe("Either") {
        val type = StringMonoid::class.java
        val even = { x: Int -> if (x % 2 == 0) Maybe.Just(x / 2) else Maybe.None<Int>() }
        val positive = { x: Int -> if (x > 0) Maybe.Just(x - 1) else Maybe.None<Int>() }
        val samples = listOf(Either.Right<StringMonoid, Int>(4), Either.Right(3), Either.Right(0), Either.Left("e".toStringMonoid()))

        context("with a monoid dictionary") {
            val strings = MonoidOf("") { a, b -> a + b }
            val maybe = object : MaybeApplicative {}
            val right = Either.Right<String, Int>(3)
            val dropped = Either.Left<String, Int>("")

            it("uses the supplied identity for discarded rights") {
                right.mapFilter(strings, even) shouldBe dropped
                right.filter(strings) { it > 3 } shouldBe dropped
                right.collect(strings) { it.takeIf { x -> x > 3 } } shouldBe dropped
                right.wither(strings, maybe) { Maybe.Just(even(it)) } shouldBe Maybe.Just(dropped)
                right.filterA(strings, maybe) { Maybe.Just(it > 3) } shouldBe Maybe.Just(dropped)
            }

            it("keeps mapped rights and preserves existing lefts without running the predicate") {
                right.collect(strings) { "n$it" } shouldBe Either.Right("n3")
                val left = Either.Left<String, Int>("error")
                left.filter(strings) { error("unexpected predicate") } shouldBe left
                left.filterA(strings, maybe) { error("unexpected effect") } shouldBe Maybe.Just(left)
            }

            it("matches class-backed filtering for both branches") {
                val monoid = MonoidOf.from(type)
                val keep = { x: Int -> x > 1 }
                val partial = { x: Int -> x.takeIf(keep) }
                val effect = { x: Int -> Maybe.Just(even(x)) }
                val predicate = { x: Int -> Maybe.Just(keep(x)) }
                samples.forEach { value ->
                    value.mapFilter(monoid, even) shouldBe value.mapFilter(type, even)
                    value.filter(monoid, keep) shouldBe value.filter(type, keep)
                    value.collect(monoid, partial) shouldBe value.collect(type, partial)
                    value.wither(monoid, maybe, effect) shouldBe value.wither(type, maybe, effect)
                    value.filterA(monoid, maybe, predicate) shouldBe value.filterA(type, maybe, predicate)
                }
            }

            it("does not construct an identity for a left or a retained right") {
                val token = SingletonMonoid::class.java
                val left = Either.Left<SingletonMonoid, Int>(SingletonMonoid)
                val kept = Either.Right<SingletonMonoid, Int>(1)
                left.filter(token) { false } shouldBe left
                kept.filter(token) { true } shouldBe kept
            }
        }

        context("as Filterable") {
            val law = FilterableLaw(object : EitherFilterable<StringMonoid> { override val type = type })

            it("should satisfy laws") { samples.forEach { law.assertSatisfyingFilterableLaw(it, even, positive, { x -> x > 1 }, { x -> x + 1 }) } }

            it("should turn a dropped Right into Left(mzero)") {
                Either.Right<StringMonoid, Int>(1).filter(type) { it > 1 } shouldBe Either.Left("".toStringMonoid())
                Either.Right<StringMonoid, Int>(2).filter(type) { it > 1 } shouldBe Either.Right(2)
                Either.Right<StringMonoid, Int>(3).mapFilter(type, even) shouldBe Either.Left("".toStringMonoid())
                Either.Right<StringMonoid, Int>(3).collect(type) { "n$it" } shouldBe Either.Right("n3")
            }

            it("should keep Left unchanged") {
                Either.Left<StringMonoid, Int>("e".toStringMonoid()).filter(type) { true } shouldBe Either.Left("e".toStringMonoid())
            }
        }

        context("as Witherable") {
            val law = WitherableLaw(object : EitherWitherable<StringMonoid> { override val type = type })
            val maybe = object : MaybeApplicative {}

            it("should satisfy laws") { samples.forEach { law.assertSatisfyingWitherableLaw(it, even) { x -> x > 1 } } }

            it("should wither and filterA with an effect") {
                Either.Right<StringMonoid, Int>(4).wither(type, maybe) { Maybe.Just(even(it)) } shouldBe Maybe.Just(Either.Right<StringMonoid, Int>(2))
                Either.Right<StringMonoid, Int>(1).filterA(type, maybe) { Maybe.Just(it > 1) } shouldBe Maybe.Just(Either.Left<StringMonoid, Int>("".toStringMonoid()))
            }
        }
    }
})

private object SingletonMonoid : Monoid<Unit, SingletonMonoid> {
    override fun op(a: SingletonMonoid, b: SingletonMonoid) = this
    override fun mzero() = this
}
