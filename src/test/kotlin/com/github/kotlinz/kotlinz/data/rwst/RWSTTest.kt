package com.github.kotlinz.kotlinz.data.rwst

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.identity.IdentityMonad
import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.data.io.IOMonadIO
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.listk.ListKMonad
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeMonad
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.law.IdentityToMaybe
import com.github.kotlinz.kotlinz.law.MFunctorLaw
import com.github.kotlinz.kotlinz.law.MonadIOLaw
import com.github.kotlinz.kotlinz.law.MonadReaderLaw
import com.github.kotlinz.kotlinz.law.MonadStateLaw
import com.github.kotlinz.kotlinz.law.MonadTransLaw
import com.github.kotlinz.kotlinz.law.MonadWriterLaw
import com.github.kotlinz.kotlinz.law.ObservedMonadLaw
import com.github.kotlinz.kotlinz.type.monad.Monad
import com.github.kotlinz.kotlinz.type.transformation.MaybeToListK
import com.github.kotlinz.kotlinz.type.transformation.NaturalTransformation
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class RWSTTest : DescribeSpec({
    describe("RWST") {
        val type = StringMonoid::class.java
        val identity = object : IdentityMonad {}
        val maybe = object : MaybeMonad {}
        val io = object : IOMonadIO {}
        val w = { s: String -> StringMonoid(s) }
        fun <F> instance(monad: Monad<F>) = object : RWSTMonadReader<F, Int, StringMonoid, Int>, RWSTMonadWriter<F, Int, StringMonoid, Int>,
            RWSTMonadState<F, Int, StringMonoid, Int>, RWSTMonadTrans<F, Int, StringMonoid, Int> {
            override val monad = monad
            override val type = type
        }
        val id = instance(identity)
        val observe = { v: K1<*, *> -> (v as RWST<*, Int, *, Int, *>).run(2, 10) }
        val combine = { a: StringMonoid, b: StringMonoid -> w(a.value + b.value) }

        context("fmap") {
            val reverse = MonoidOf(StringMonoid("")) { a, b -> StringMonoid(b.value + a.value) }
            val reverseFunctor = object : RWSTFunctorWithMonoid<Identity.T, Int, StringMonoid, Int> {
                override val monad = identity
                override val logMonoid = reverse
            }
            val next = RWST.tell<Identity.T, Int, StringMonoid, Int>(identity, type, StringMonoid("b"))

            it("preserves the source dictionary for subsequent binds") {
                val source = RWST.tell<Identity.T, Int, StringMonoid, Int>(identity, reverse, StringMonoid("a"))
                listOf(source fmap { it }, id.fmap({ it }, source)).forEach { mapped ->
                    (mapped bind { next }).run(2, 10) shouldBe Identity(Triple(Unit, 10, StringMonoid("ba")))
                    mapped.logMonoid shouldBe reverse
                    shouldThrow<IllegalStateException> { mapped.type }
                }
            }

            it("preserves the source class and combination order") {
                val source = RWST.tell<Identity.T, Int, StringMonoid, Int>(identity, type, StringMonoid("a"))
                listOf(source fmap { it }, reverseFunctor.fmap({ it }, source)).forEach { mapped ->
                    (mapped bind { next }).run(2, 10) shouldBe Identity(Triple(Unit, 10, StringMonoid("ab")))
                    mapped.type shouldBe type
                }
            }
        }

        context("ap and bind") {
            it("threads each function branch's state and combines logs using the instance dictionary") {
                val list = object : ListKMonad {}
                val reverse = MonoidOf("") { a, b -> b + a }
                val instance = RWSTInstance<ListK.T, Int, String, Int>(list, MonoidOf("") { a, b -> a + b })
                val functions = RWST<ListK.T, Int, String, Int, (Int) -> Int>(list, reverse) { r, s ->
                    listKOf(Triple({ x: Int -> x + r }, s + 1, "f"), Triple({ x: Int -> x * r }, s + 2, "g"))
                }
                val argument = RWST<ListK.T, Int, String, Int, Int>(list, reverse) { r, s ->
                    listKOf(Triple(s, s + r, "a"), Triple(-s, s - r, "b"))
                }

                val applied = instance.ap(functions, argument)
                val bound = instance.bind({ f -> instance.fmap(f, argument) }, functions)
                applied.run(2, 10) shouldBe listKOf(
                    Triple(13, 13, "fa"), Triple(-9, 9, "fb"),
                    Triple(24, 14, "ga"), Triple(-24, 10, "gb")
                )
                bound.run(2, 10) shouldBe applied.run(2, 10)
                applied.logMonoid shouldBe instance.logMonoid
                bound.logMonoid shouldBe instance.logMonoid
            }

            it("skips the argument when the function returns None") {
                val function = RWST<Maybe.T, Int, StringMonoid, Int, (Int) -> Int>(maybe, type) { _, _ -> Maybe.None() }
                val argument = RWST<Maybe.T, Int, StringMonoid, Int, Int>(maybe, type) { _, _ -> error("Argument ran") }
                val none = Maybe.None<Triple<Int, Int, StringMonoid>>()

                (argument ap function).run(2, 10) shouldBe none
                (function bind { f -> argument fmap f }).run(2, 10) shouldBe none
            }
        }

        context("as Monad over Identity") {
            val f = { x: Int -> RWST<Identity.T, Int, StringMonoid, Int, Int>(identity, type) { r, s -> Identity(Triple(x + r, s * 2, w("f"))) } }
            val g = { x: Int -> RWST<Identity.T, Int, StringMonoid, Int, Int>(identity, type) { r, s -> Identity(Triple(x * s, s + r, w("g"))) } }

            it("should satisfy laws") { ObservedMonadLaw(id, observe).assertSatisfyingMonadLaw(1, RWST.get(identity, type), f, g) }
        }

        context("as Monad over IO") {
            val unsafe = { v: K1<*, *> -> IO.narrow((v as RWST<IO.T, Int, *, Int, *>).run(2, 10)).unsafeRun() }
            val f = { x: Int -> RWST<IO.T, Int, StringMonoid, Int, Int>(io, type) { r, s -> IO { Triple(x + r, s + 1, w("f")) } } }

            it("should satisfy laws") { ObservedMonadLaw(instance(io), unsafe).assertSatisfyingMonadLaw(1, RWST.pure(io, type, 1), f, f) }
        }

        context("as MTL") {
            it("should satisfy MonadReader laws") { MonadReaderLaw(id, observe).assertSatisfyingMonadReaderLaw(id.reader { it + 1 }, { it * 2 }, { it - 1 }) }
            it("should satisfy MonadWriter laws") { MonadWriterLaw(id, w(""), combine, observe).assertSatisfyingMonadWriterLaw(1, w("a"), w("b")) }
            it("should satisfy MonadState laws") { MonadStateLaw(id, observe).assertSatisfyingMonadStateLaw(1, 2) { it * 10 } }
        }

        context("as MonadTrans / MonadIO / MFunctor") {
            val f = { x: Int -> if (x > 1) Maybe.None() else Maybe.Just(x + 1) }
            fun <F, G> mfunctor(target: Monad<G>) = object : RWSTMFunctor<F, G, Int, StringMonoid, Int> {
                override val target = target
                override val type = type
            }

            it("should satisfy MonadTrans laws") { MonadTransLaw(maybe, instance(maybe), observe).assertSatisfyingMonadTransLaw(1, Maybe.Just(1), f) }

            it("should satisfy MonadIO laws") {
                val monadIO = object : RWSTMonadIO<IO.T, Int, StringMonoid, Int> {
                    override val monad = io
                    override val type = type
                }
                val unsafe = { v: K1<*, *> -> IO.narrow((v as RWST<IO.T, Int, *, Int, *>).run(2, 10)).unsafeRun() }
                MonadIOLaw(monadIO, unsafe).assertSatisfyingMonadIOLaw(1, IO { 1 }) { x -> IO { x + 1 } }
            }

            it("preserves the log class through member and generic hoists") {
                val source = id.tell(w("a"))
                val generic = mfunctor<Identity.T, Maybe.T>(maybe)

                source.hoist(maybe, IdentityToMaybe).type shouldBe type
                generic.hoist(IdentityToMaybe, source).type shouldBe type
            }

            it("should satisfy MFunctor laws") {
                MFunctorLaw.identity(mfunctor<Maybe.T, Maybe.T>(maybe), RWST.tell<Maybe.T, Int, StringMonoid, Int>(maybe, type, w("a")), observe)
                MFunctorLaw.composition(
                    mfunctor<Identity.T, Maybe.T>(maybe),
                    mfunctor<Maybe.T, ListK.T>(object : ListKMonad {}),
                    mfunctor<Identity.T, ListK.T>(object : ListKMonad {}),
                    IdentityToMaybe, MaybeToListK, RWST.ask<Identity.T, Int, StringMonoid, Int>(identity, type), observe
                )
            }
        }

        context("with a log dictionary") {
            val logMonoid = MonoidOf<List<String>>(emptyList()) { a, b -> a + b }

            it("sequences logs in order while reading the environment and threading state") {
                val program = RWST.fx<Identity.T, Int, List<String>, Int, Int>(identity, logMonoid) {
                    val r = RWST.ask<Identity.T, Int, List<String>, Int>(identity, logMonoid).bind()
                    RWST.tell<Identity.T, Int, List<String>, Int>(identity, logMonoid, listOf("environment=$r")).bind()
                    val delta = RWST.lift<Identity.T, Int, List<String>, Int, Int>(identity, logMonoid, Identity(r)).bind()
                    RWST.modify<Identity.T, Int, List<String>, Int>(identity, logMonoid) { it + delta }.bind()
                    val s = RWST.get<Identity.T, Int, List<String>, Int>(identity, logMonoid).bind()
                    RWST.tell<Identity.T, Int, List<String>, Int>(identity, logMonoid, listOf("state=$s")).bind()
                    s
                }

                program.run(2, 10) shouldBe Identity(Triple(12, 12, listOf("environment=2", "state=12")))
            }

            it("preserves list log order around a lifted IO action") {
                val program = RWST.fx<IO.T, Unit, List<String>, Int, Int>(io, logMonoid) {
                    RWST.tell<IO.T, Unit, List<String>, Int>(io, logMonoid, listOf("start")).bind()
                    val value = RWST.liftIO<IO.T, Unit, List<String>, Int, Int>(io, logMonoid, IO { 42 }).bind()
                    RWST.tell<IO.T, Unit, List<String>, Int>(io, logMonoid, listOf("value=$value")).bind()
                    value
                }

                IO.narrow(program.run(Unit, 0)).unsafeRun() shouldBe Triple(42, 0, listOf("start", "value=42"))
            }

            it("uses the source log order when binding after a generic identity hoist") {
                val reverse = MonoidOf("") { a, b -> b + a }
                val source = RWST.tell<Identity.T, Int, String, Int>(identity, reverse, "a")
                val generic = object : RWSTMFunctorWithMonoid<Identity.T, Identity.T, Int, String, Int> {
                    override val target = identity
                    override val logMonoid = MonoidOf("") { a, b -> a + b }
                }

                val program = generic.hoist(NaturalTransformation.identity(), source) bind {
                    RWST.tell(identity, reverse, "b")
                }

                program.run(2, 10) shouldBe Identity(Triple(Unit, 10, "ba"))
            }

            it("preserves the dictionary when changing the base monad") {
                val first = RWST<Identity.T, Int, List<String>, Int, Int>(identity, logMonoid) { r, s ->
                    Identity(Triple(r, s + r, listOf("environment=$r")))
                }
                val program = first.hoist(maybe, IdentityToMaybe) bind { r ->
                    RWST.writer<Maybe.T, Int, List<String>, Int, Int>(maybe, logMonoid, Pair(r * 2, listOf("done")))
                }

                program.run(2, 10) shouldBe Maybe.Just(Triple(4, 12, listOf("environment=2", "done")))
            }
        }

        context("with primitives") {
            it("should read, write and update state") {
                val program = RWST.ask<Identity.T, Int, StringMonoid, Int>(identity, type) bind { r ->
                    RWST.tell<Identity.T, Int, StringMonoid, Int>(identity, type, w("r=$r")) bind {
                        RWST.modify<Identity.T, Int, StringMonoid, Int>(identity, type) { it + r } bind { RWST.get(identity, type) }
                    }
                }
                program.type shouldBe type
                program.run(2, 10) shouldBe Identity(Triple(12, 12, w("r=2")))
                program.eval(2, 10) shouldBe Identity(Pair(12, w("r=2")))
                program.exec(2, 10) shouldBe Identity(Pair(12, w("r=2")))
            }

            it("should modify the environment locally") {
                RWST.ask<Identity.T, Int, StringMonoid, Int>(identity, type).local { it * 5 }.run(2, 0) shouldBe Identity(Triple(10, 0, w("")))
            }

            it("should listen and censor the log") {
                val logged = RWST.writer<Identity.T, Int, StringMonoid, Int, Int>(identity, type, Pair(1, w("a")))
                logged.listen().run(0, 0) shouldBe Identity(Triple(Pair(1, w("a")), 0, w("a")))
                logged.censor { w(it.value.uppercase()) }.run(0, 0) shouldBe Identity(Triple(1, 0, w("A")))
            }

            it("should short-circuit with an inner None") {
                val program = RWST.lift<Maybe.T, Int, StringMonoid, Int, Int>(maybe, type, Maybe.None()) bind { RWST.put(maybe, type, it) }
                program.run(0, 0) shouldBe Maybe.None<Triple<Unit, Int, StringMonoid>>()
            }

            it("should swap the base with hoist") {
                RWST.gets<Identity.T, Int, StringMonoid, Int, Int>(identity, type) { it + 1 }.hoist(maybe, IdentityToMaybe).run(0, 1) shouldBe Maybe.Just(Triple(2, 1, w("")))
            }
        }

        context("fx") {
            it("should combine all three effects") {
                val program = RWST.fx<Identity.T, Int, StringMonoid, Int, Int>(identity, type) {
                    val r = RWST.ask<Identity.T, Int, StringMonoid, Int>(identity, type).bind()
                    RWST.tell<Identity.T, Int, StringMonoid, Int>(identity, type, w("r=$r")).bind()
                    RWST.modify<Identity.T, Int, StringMonoid, Int>(identity, type) { it + r }.bind()
                    r * 10
                }
                program.run(2, 10) shouldBe Identity(Triple(20, 12, w("r=2")))
            }

            it("should defer IO effects and allow running repeatedly") {
                var count = 0
                val program = RWST.fx<IO.T, Int, StringMonoid, Int, Int>(io, type) {
                    val x = RWST.liftIO<IO.T, Int, StringMonoid, Int, Int>(io, type, IO { count += 1; count }).bind()
                    RWST.modify<IO.T, Int, StringMonoid, Int>(io, type) { it + x }.bind()
                    x
                }
                count shouldBe 0
                IO.narrow(program.run(0, 10)).unsafeRun() shouldBe Triple(1, 11, w(""))
                IO.narrow(program.run(0, 10)).unsafeRun() shouldBe Triple(2, 12, w(""))
            }
        }
    }
})
