package com.github.kotlinz.kotlinz.data.freeselective

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.const.Const
import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeSelective
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.state.State
import com.github.kotlinz.kotlinz.data.state.StateMonad
import com.github.kotlinz.kotlinz.law.ApplicativeLaw
import com.github.kotlinz.kotlinz.law.FunctorLaw
import com.github.kotlinz.kotlinz.law.SelectiveLaw
import com.github.kotlinz.kotlinz.type.group.Monoid
import com.github.kotlinz.kotlinz.type.monad.MonadSelective
import com.github.kotlinz.kotlinz.type.transformation.NaturalTransformation
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

private class Read<A>(val key: String, val parse: (String) -> A): K1<Read.T, A> {
    class T
}

private fun <A> read(key: String, parse: (String) -> A): FreeSelective<Read.T, A> = FreeSelective.lift(Read(key, parse))

private fun config(values: Map<String, String>) = object : NaturalTransformation<Read.T, Maybe.T> {
    override fun <A> invoke(fa: K1<Read.T, A>): Maybe<A> =
        (fa as Read<A>).let { r -> values[r.key]?.let { Maybe.Just(r.parse(it)) } ?: Maybe.None() }
}

private val keys = object : NaturalTransformation<Read.T, K1<Const.T, StringMonoid>> {
    override fun <B> invoke(fa: K1<Read.T, B>): Const<StringMonoid, B> = Const(StringMonoid((fa as Read<B>).key + ";"))
}

private typealias Trace = K1<State.T, List<String>>

private fun trace(values: Map<String, String>) = object : NaturalTransformation<Read.T, Trace> {
    override fun <A> invoke(fa: K1<Read.T, A>): State<List<String>, A> =
        (fa as Read<A>).let { r -> State { log: List<String> -> Pair(r.parse(values.getValue(r.key)), log + r.key) } }
}

private fun lowerMaybe(v: K1<*, *>): Maybe<*> {
    @Suppress("UNCHECKED_CAST")
    return Maybe.narrow((v as FreeSelective<Maybe.T, Any?>).retract(object : MaybeSelective {}))
}

private fun <L, R> left(v: L): Either<L, R> = Either.Left(v)
private fun <L, R> right(v: R): Either<L, R> = Either.Right(v)

class FreeSelectiveTest : DescribeSpec({
    describe("FreeSelective") {
        val selective = FreeSelective.selective<Maybe.T>()
        fun <A> lift(m: Maybe<A>) = FreeSelective.lift(m)

        context("as Functor") {
            it("should satisfy laws") {
                FunctorLaw(selective) { a, b -> lowerMaybe(a) == lowerMaybe(b) }
                    .assertSatisfyingFunctorLaw(lift(Maybe.Just(1)), { it + 1 }, { it.toString() })
            }
        }

        context("as Applicative") {
            it("should satisfy laws") {
                ApplicativeLaw(selective) { a, b -> lowerMaybe(a) == lowerMaybe(b) }.assertSatisfyingApplicativeLaw(
                    lift(Maybe.Just(1)), 3, lift(Maybe.Just { s: String -> "$s!" }), lift(Maybe.Just { n: Int -> "#$n" }), { n: Int -> "$n" })
            }
        }

        context("as Selective") {
            val add = { a: Int -> { b: Int -> a + b } }
            listOf(left<Int, Int>(1), right(2)).forEach { e ->
                it("should satisfy laws with $e") {
                    SelectiveLaw(selective) { a, b -> lowerMaybe(a) == lowerMaybe(b) }.assertSatisfyingSelectiveLaw(
                        lift(Maybe.Just(left<Int, Int>(2))), lift(Maybe.Just(left<Int, (Int) -> Int>(3))), lift(Maybe.Just(add)),
                        lift(Maybe.Just(e)), e, lift(Maybe.Just { n: Int -> n + 1 }), lift(Maybe.None()))
                }
            }
        }

        context("programs") {
            val s = FreeSelective.selective<Read.T>()
            val program = FreeSelective.narrow(s.ifS(read("verbose") { it == "yes" }, read("log") { it }, FreeSelective.pure("quiet")))

            it("should use only the selected Maybe result") {
                Maybe.narrow(program.foldMap(config(mapOf("verbose" to "no")), object : MaybeSelective {})) shouldBe Maybe.Just("quiet")
                Maybe.narrow(program.foldMap(config(mapOf("verbose" to "yes", "log" to "on")), object : MaybeSelective {})) shouldBe Maybe.Just("on")
                Maybe.narrow(program.foldMap(config(mapOf("verbose" to "yes")), object : MaybeSelective {})) shouldBe Maybe.None<String>()
            }

            it("should only run handler maps when the outer Maybe condition is Left") {
                var calls = 0
                val handler = lift(Maybe.Just(40)).fmap { value ->
                    calls++
                    { input: Int -> value + input }
                }
                val nestedHandler = selective.select(lift(Maybe.Just(left<Unit, (Int) -> Int>(Unit))),
                    handler.fmap { function -> { _: Unit -> function } })

                fun apply(condition: Maybe<Either<Int, Int>>) =
                    lowerMaybe(selective.select(lift(condition), nestedHandler))

                apply(Maybe.Just(right(42))) shouldBe Maybe.Just(42)
                apply(Maybe.None()) shouldBe Maybe.None<Int>()
                calls shouldBe 0
                apply(Maybe.Just(left(2))) shouldBe Maybe.Just(42)
                calls shouldBe 1
            }

            it("should translate a discarded Maybe branch eagerly") {
                val log = read<String>("log") { error("log was parsed") }
                val failingProgram = FreeSelective.narrow(s.ifS(read("verbose") { it == "yes" }, log, FreeSelective.pure("quiet")))
                val values = mapOf("verbose" to "no", "log" to "on")

                shouldThrow<IllegalStateException> {
                    failingProgram.foldMap(config(values), object : MaybeSelective {})
                }.message shouldBe "log was parsed"
            }

            it("should run only the selected deferred State effects") {
                val monad = object : MonadSelective<Trace>, StateMonad<List<String>> {}
                State.narrow(program.foldMap(trace(mapOf("verbose" to "no")), monad)).run(listOf()) shouldBe Pair("quiet", listOf("verbose"))
                State.narrow(program.foldMap(trace(mapOf("verbose" to "yes", "log" to "on")), monad)).run(listOf()) shouldBe
                    Pair("on", listOf("verbose", "log"))
            }

            it("should list every possible and every necessary instruction statically") {
                program.effects().map { (it as Read<*>).key } shouldBe listOf("verbose", "log")
                program.necessaryEffects().map { (it as Read<*>).key } shouldBe listOf("verbose")
                program.analyze(StringMonoid::class.java, keys).value shouldBe "verbose;log;"
            }

            it("should construct one monoid and accumulate even skippable instructions in order") {
                val summaries = listOf("verbose", "log", "fallback").associateWith { AnalysisMonoid("$it;") }
                val analysis = object : NaturalTransformation<Read.T, K1<Const.T, AnalysisMonoid>> {
                    override fun <A> invoke(fa: K1<Read.T, A>): Const<AnalysisMonoid, A> =
                        Const(summaries.getValue((fa as Read<A>).key))
                }
                val branchingProgram = FreeSelective.narrow(
                    s.ifS(read("verbose") { it == "yes" }, read("log") { it }, read("fallback") { it })
                )
                val before = AnalysisMonoid.constructions

                branchingProgram.analyze(AnalysisMonoid::class.java, analysis).value shouldBe "verbose;log;fallback;"
                AnalysisMonoid.constructions - before shouldBe 1
            }

            listOf(left<Unit, Unit>(Unit), right<Unit, Unit>(Unit)).forEach { initial ->
                it("should collect a deep chain in order with a pure ${initial::class.simpleName} condition") {
                    val instructions = List(50_000) { index -> Read(index.toString()) { Unit } }
                    val start: FreeSelective<Read.T, *> = FreeSelective.pure<Read.T, Either<Unit, Unit>>(initial)
                    val deepProgram = instructions.fold(start) { condition, instruction ->
                        // Static collectors never read the result type of a Select condition.
                        @Suppress("UNCHECKED_CAST")
                        val erasedCondition = condition as FreeSelective<Read.T, Either<Unit, Unit>>
                        FreeSelective.Select(erasedCondition, instruction) { _, _ -> error("Collection must not evaluate the program") }
                    }

                    deepProgram.effects() shouldBe instructions
                    deepProgram.necessaryEffects() shouldBe instructions.take(if (initial is Either.Left<*, *>) 1 else 0)
                }
            }

            it("should hoist and interpret deep left-associated applications in effect order") {
                val count = 50_000
                val start = Read("start") { 0 }
                val increments = List(count) { index -> Read(index.toString()) { { n: Int -> n + 1 } } }
                val deepProgram = increments.fold(FreeSelective.lift(start)) { accumulated, instruction ->
                    s.ap(FreeSelective.lift(instruction), accumulated)
                }
                val skipped = Read("skipped") { { _: Unit -> -1 } }
                val branched = s.select(deepProgram.fmap { right<Unit, Int>(it) }, FreeSelective.lift(skipped))
                val expectedOrder = increments.asReversed() + listOf(start, skipped)

                val translated = mutableListOf<Read<*>>()
                val translation = object : NaturalTransformation<Read.T, Maybe.T> {
                    override fun <A> invoke(fa: K1<Read.T, A>): Maybe<A> {
                        val instruction = fa as Read<A>
                        translated.add(instruction)
                        return if (instruction === skipped) Maybe.None() else Maybe.Just(instruction.parse(""))
                    }
                }
                val target = object : MaybeSelective {}

                (deepProgram as FreeSelective.Select<Read.T, *, *, Int>).effect shouldBe start
                branched.effects() shouldBe expectedOrder
                branched.foldMap(translation, target) shouldBe Maybe.Just(count)
                translated shouldBe expectedOrder
                translated.clear()

                val hoisted = branched.hoist(translation)
                translated shouldBe expectedOrder
                hoisted.retract(target) shouldBe Maybe.Just(count)
            }

            it("should support exhaustive matching and expose the last instruction of a composed program") {
                val condition = read("condition") { left<Unit, Int>(Unit) }
                val handler = Read("handler") { { _: Unit -> 20 } }
                val composed = s.select(condition, FreeSelective.lift(handler)).fmap { it + 2 }

                fun lastEffect(program: FreeSelective<Read.T, Int>): K1<Read.T, *>? = when (program) {
                    is FreeSelective.Pure -> null
                    is FreeSelective.Select<Read.T, *, *, *> -> program.effect
                }

                fun <X, Y> rebuild(step: FreeSelective.Select<Read.T, X, Y, Int>): FreeSelective<Read.T, Int> =
                    FreeSelective.Select(step.condition, step.effect, step.combine)

                lastEffect(FreeSelective.pure(0)) shouldBe null
                lastEffect(composed) shouldBe handler
                val rebuilt = rebuild(composed as FreeSelective.Select<Read.T, *, *, Int>)
                rebuilt.effects() shouldBe composed.effects()
                rebuilt.foldMap(config(mapOf("condition" to "", "handler" to "")), object : MaybeSelective {}) shouldBe Maybe.Just(22)
            }

            it("should hoist into another functor") {
                val hoisted = program.hoist(config(mapOf("verbose" to "yes", "log" to "on")))
                Maybe.narrow(hoisted.retract(object : MaybeSelective {})) shouldBe Maybe.Just("on")
            }

            it("should fold a deep map chain rebuilt from its public Select properties") {
                fun <X, Y> rebuild(step: FreeSelective.Select<Read.T, X, Y, String>): FreeSelective<Read.T, String> =
                    FreeSelective.Select(step.condition, step.effect, step.combine)

                val count = 50_000
                val deepProgram = (1..count).fold(read("start", String::toInt)) { program, _ ->
                    program.fmap { it + 1 }
                }.fmap { "result=${it * 2}" }
                val rebuilt = rebuild(deepProgram as FreeSelective.Select<Read.T, *, *, String>)

                rebuilt.foldMap(config(mapOf("start" to "3")), object : MaybeSelective {}) shouldBe
                    Maybe.Just("result=${(3 + count) * 2}")
            }

            it("should treat lifted instructions as necessary") {
                read("a") { it }.necessaryEffects().size shouldBe 1
                FreeSelective.pure<Read.T, Int>(1).effects() shouldBe listOf()
            }
        }
    }
})

internal class AnalysisMonoid(val value: String) : Monoid<String, AnalysisMonoid> {
    constructor() : this("") {
        constructions++
    }

    override fun op(a: AnalysisMonoid, b: AnalysisMonoid) = AnalysisMonoid(a.value + b.value)
    override fun mzero() = AnalysisMonoid("")

    companion object {
        var constructions = 0
            private set
    }
}
