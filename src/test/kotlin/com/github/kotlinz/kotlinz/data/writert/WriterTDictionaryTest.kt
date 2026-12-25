package com.github.kotlinz.kotlinz.data.writert

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.data.either.EitherMonadError
import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.identity.IdentityMonad
import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.data.io.IOMonadIO
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.data.state.State
import com.github.kotlinz.kotlinz.data.state.StateMonadState
import com.github.kotlinz.kotlinz.law.TransformerBases
import com.github.kotlinz.kotlinz.syntax.fx
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class WriterTDictionaryTest : DescribeSpec({
    val identity = object : IdentityMonad {}
    val logs = MonoidOf<List<String>>(emptyList()) { left, right -> left + right }

    describe("WriterT with a log dictionary") {
        val logType = StringMonoid::class.java
        val ordinary = MonoidOf.from(logType)
        val reversed = MonoidOf(StringMonoid()) { a, b -> StringMonoid(b.value + a.value) }
        val classFunctor = object : WriterTFunctor<Identity.T, StringMonoid> {
            override val monad = identity
            override val type = logType
        }

        context("error recovery over Either") {
            val base = object : EitherMonadError<String> {}
            val classErrors = object : WriterTMonadError<K1<Either.T, String>, StringMonoid, String> {
                override val monad = base
                override val type = logType
            }
            val next = WriterT.writer(base, ordinary, Pair(2, StringMonoid("b")))

            it("keeps the source log dictionary through recovery and attempt with either instance") {
                val source = WriterT.writer(base, reversed, Pair(1, StringMonoid("a")))
                listOf(classErrors, WriterT.monadError(base, ordinary)).forEach { errors ->
                    val handled = errors.handleErrorWith({ error("unexpected recovery") }, source)

                    listOf(handled, errors.attempt(source)).forEach { value ->
                        val result = WriterT.narrow(value)
                        (result bind { next }).run shouldBe Either.Right<String, Pair<Int, StringMonoid>>(Pair(2, StringMonoid("ba")))
                        result.logMonoid shouldBe reversed
                        shouldThrow<IllegalStateException> { result.type }
                    }
                }
            }

            it("keeps the source log class through recovery and attempt") {
                val source = WriterT.writer(base, logType, Pair(1, StringMonoid("a")))
                val errors = WriterT.monadError(base, reversed)
                val handled = errors.handleErrorWith({ error("unexpected recovery") }, source)

                listOf(handled, errors.attempt(source)).forEach { value ->
                    val result = WriterT.narrow(value)
                    (result bind { next }).run shouldBe Either.Right<String, Pair<Int, StringMonoid>>(Pair(2, StringMonoid("ab")))
                    result.type shouldBe logType
                }
            }
        }

        it("preserves the source dictionary through both functor instances") {
            val source = WriterT.writer(identity, reversed, Pair(1, StringMonoid("a")))
            val next = { value: Int -> WriterT.writer(identity, ordinary, Pair(value, StringMonoid("b"))) }

            listOf(classFunctor, WriterT.instance(identity, ordinary)).forEach { functor ->
                val mapped = WriterT.narrow(functor.fmap({ it }, source))

                (mapped bind next).run shouldBe Identity(Pair(1, StringMonoid("ba")))
                mapped.logMonoid shouldBe reversed
                shouldThrow<IllegalStateException> { mapped.type }
            }
        }

        it("keeps the source log class when mapping through a dictionary") {
            val source = WriterT.writer(identity, logType, Pair(1, StringMonoid("a")))
            val mapped = WriterT.narrow(WriterT.instance(identity, reversed).fmap(Int::toString, source))

            mapped.type shouldBe logType
            mapped.logMonoid shouldBe source.logMonoid
        }

        it("maps the base effect exactly once") {
            var calls = 0
            val base = object : IdentityMonad {
                override fun <A, B> fmap(f: (A) -> B, v: K1<Identity.T, A>): Identity<B> {
                    calls++
                    return super.fmap(f, v)
                }
            }
            val source = WriterT.writer(base, logs, Pair(1, listOf("a")))
            val mapped = WriterT.narrow(WriterT.instance(base, logs).fmap(Int::toString, source))

            calls shouldBe 1
            mapped.run shouldBe Identity(Pair("1", listOf("a")))
        }

        it("combines typed logs in sequencing order over Identity") {
            val start = WriterT(identity, logs, Identity(Pair(1, listOf("start"))))
            val result = start bind { value -> WriterT.writer(identity, logs, Pair(value + 1, listOf("finish"))) }
            val (value, log) = Identity.narrow(result.run).value
            val typedLog: List<String> = log

            value shouldBe 2
            typedLog shouldBe listOf("start", "finish")
        }

        it("accumulates typed tell logs in fx and exposes the supplied dictionary") {
            val program = WriterT.fx(identity, logs) {
                WriterT.tell(identity, logs, listOf("start")).bind()
                WriterT.tell(identity, logs, listOf("finish")).bind()
                42
            }

            val (value, log: List<String>) = Identity.narrow(program.run).value
            value shouldBe 42
            log shouldBe listOf("start", "finish")
            program.logMonoid shouldBe logs
            shouldThrow<IllegalStateException> { program.type }
        }

        it("exposes the log class and dictionary when created with a class") {
            val program = WriterT.fx(identity, logType) {
                WriterT.tell(identity, logType, StringMonoid("start")).bind()
                42
            }

            program.type shouldBe logType
            program.logMonoid.empty shouldBe StringMonoid("")
            Identity.narrow(program.run).value shouldBe Pair(42, StringMonoid("start"))
        }

        it("uses the dictionary identity for pure and lift") {
            val pure = WriterT.pure(identity, logs, 1)
            val lifted = WriterT.lift(identity, logs, Identity(2))
            val next = WriterT.writer(identity, logs, Pair(2, listOf("next")))

            pure.run shouldBe Identity(Pair(1, emptyList<String>()))
            lifted.run shouldBe Identity(Pair(2, emptyList<String>()))
            (pure bind { next }).run shouldBe next.run
        }

        it("lifts through MonadTrans with an empty log") {
            val instance = WriterT.monadTrans(identity, logs)
            val lifted = WriterT.narrow(instance.lift(Identity(2)))

            lifted.run shouldBe Identity(Pair(2, emptyList<String>()))
            lifted.logMonoid shouldBe logs
        }

        it("scopes the reader environment while preserving the log") {
            val base = TransformerBases.readerT
            val reader = WriterT.monadReader(base, logs)
            val program = reader.fx {
                val environment = reader.ask().bind()
                WriterT.tell(base, logs, listOf("environment=$environment")).bind()
                environment
            }

            val scoped = WriterT.narrow(reader.local({ it + 1 }, program))

            TransformerBases.runReader(scoped.run) shouldBe Identity(Pair(4, listOf("environment=4")))
            scoped.logMonoid shouldBe logs
        }

        it("lifts State transitions with an empty list log") {
            val state = WriterT.monadState(object : StateMonadState<Int> {}, logs)
            val program = WriterT.narrow(state.state { n -> Pair(n, n + 1) })

            State.narrow(program.run).run(1) shouldBe Pair(Pair(1, emptyList<String>()), 2)
        }

        it("sequences state changes with logs") {
            val base = TransformerBases.stateT
            val state = WriterT.monadState(base, logs)
            val program = state.fx {
                val initial = state.get().bind()
                WriterT.tell(base, logs, listOf("initial=$initial")).bind()
                state.put(initial + 1).bind()
                val previous = state.state { Pair(it, it * 2) }.bind()
                WriterT.tell(base, logs, listOf("previous=$previous")).bind()
                state.get().bind()
            }

            TransformerBases.runState(WriterT.narrow(program).run) shouldBe
                Identity(Pair(Pair(8, listOf("initial=3", "previous=4")), 8))
        }

        it("keeps recovery logs and discards the failed branch's log") {
            val base = TransformerBases.eitherT
            val reverse = MonoidOf<List<String>>(emptyList()) { left, right -> right + left }
            val errors = WriterT.monadError(base, logs)
            val failed = WriterT.tell(base, reverse, listOf("failed")) bind { WriterT.narrow(errors.raiseError<Int>("boom")) }
            val recovered = WriterT.narrow(errors.handleErrorWith({ error ->
                WriterT.writer(base, logs, Pair(0, listOf(error)))
            }, failed))
            val program = recovered bind { value -> WriterT.writer(base, logs, Pair(value + 1, listOf("done"))) }

            TransformerBases.runEither(program.run) shouldBe
                Identity(Either.Right<String, Pair<Int, List<String>>>(Pair(1, listOf("done", "boom"))))
            recovered.logMonoid shouldBe reverse
        }

        it("lifts IO with an empty log") {
            val io = object : IOMonadIO {}
            val effect = IO { 2 }
            val instance = WriterT.monadIO(io, logs)
            val lifted = WriterT.narrow(instance.liftIO(effect))
            val companion = WriterT.liftIO(io, logs, effect)

            IO.narrow(companion.run).unsafeRun() shouldBe Pair(2, emptyList<String>())
            companion.logMonoid shouldBe logs

            IO.narrow(lifted.run).unsafeRun() shouldBe Pair(2, emptyList<String>())
            lifted.logMonoid shouldBe logs
        }

        it("combines the function log before the argument log") {
            val function = WriterT.writer(identity, logs, Pair({ n: Int -> n + 1 }, listOf("function")))
            val argument = WriterT.writer(identity, logs, Pair(1, listOf("argument")))

            (argument ap function).run shouldBe Identity(Pair(2, listOf("function", "argument")))
        }
    }
})
