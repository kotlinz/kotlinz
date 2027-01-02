package com.github.kotlinz.kotlinz.data.listt

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.data.eval.Eval
import com.github.kotlinz.kotlinz.data.eval.EvalMonadRec
import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.identity.IdentityMonad
import com.github.kotlinz.kotlinz.data.identity.IdentityMonadRec
import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.data.io.IOMonad
import com.github.kotlinz.kotlinz.data.io.IOMonadIO
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.listk.ListKMonad
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.law.ObservedMonadLaw
import com.github.kotlinz.kotlinz.type.monad.Monad
import com.github.kotlinz.kotlinz.type.monad.MonadRec
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ListTTest : DescribeSpec({
    describe("ListT") {
        val identity = object : IdentityMonad {}
        val io = object : IOMonad {}
        fun <A> ids(vararg xs: A) = ListT.fromList(identity, xs.toList())
        val observe = { v: K1<K1<ListT.T, Identity.T>, *> -> Identity.narrow(ListT.narrow(v).toList()).value }

        context("lift") {
            it("should collect a singleton list in each ListK branch") {
                val base = object : ListKMonad {}
                val lifted = ListT.lift(base, listKOf(1, 2))
                ListK.narrow(lifted.toList()).value shouldBe listOf(listOf(1), listOf(2))
            }

            it("should collect a singleton list over Identity") {
                val lifted = ListT.lift(identity, Identity(1))
                Identity.narrow(lifted.toList()) shouldBe Identity(listOf(1))
            }
        }

        context("as Monad over Identity") {
            val law = ObservedMonadLaw(object : ListTMonad<Identity.T> { override val monad = identity }, observe)
            val f = { x: Int -> ids(x, x + 1) }
            val g = { x: Int -> if (x % 2 == 0) ids(x * 10) else ids() }

            it("should satisfy laws") { law.assertSatisfyingMonadLaw(1, ids(1, 2, 3), f, g) }
            it("should satisfy laws with the empty stream") { law.assertSatisfyingMonadLaw(1, ids(), f, g) }
        }

        context("as Monad over IO with an effect log") {
            val log = mutableListOf<String>()
            val law = ObservedMonadLaw(object : ListTMonad<IO.T> { override val monad = io }) {
                IO.narrow(ListT.narrow(it).toList()).unsafeRun() to log.toList().also { log.clear() }
            }
            fun tick(x: Int): ListT<IO.T, Int> = ListT.lift(io, IO { log += "tick $x"; x })
            val f = { x: Int -> tick(x) orElse tick(x + 1) }
            val g = { x: Int -> tick(x * 10) }

            it("should satisfy laws including effect order") {
                law.assertSatisfyingMonadLaw(1, tick(1) orElse tick(2), f, g)
            }
        }

        context("as MonadPlus") {
            val instance = object : ListTMonadPlus<Identity.T> { override val monad = identity }
            val (a, b, c) = Triple(ids(1, 2), ids(3), ids<Int>())

            it("should satisfy Alternative laws") {
                listOf(a, b, c).forEach { m ->
                    observe(instance.orElse(instance.empty(), m)) shouldBe observe(m)
                    observe(instance.orElse(m, instance.empty())) shouldBe observe(m)
                }
                observe(instance.orElse(instance.orElse(a, b), c)) shouldBe observe(instance.orElse(a, instance.orElse(b, c)))
            }

            it("should preserve input IO effects when binding to mzero") {
                val effectful = object : ListTMonadPlus<IO.T> { override val monad = io }
                var calls = 0
                val source = ListT.lift(io, IO { ++calls })
                val discarded = effectful.bind({ _: Int -> effectful.mzero<Int>() }, source)

                IO.narrow(effectful.mzero<Int>().toList()).unsafeRun() shouldBe emptyList<Int>()
                calls shouldBe 0
                IO.narrow(discarded.toList()).unsafeRun() shouldBe emptyList<Int>()
                calls shouldBe 1
            }

            it("should satisfy zero laws") {
                observe(instance.bind({ x: Int -> ids(x) }, instance.mzero<Int>())) shouldBe listOf()
                observe(instance.bind({ _: Int -> instance.mzero<Int>() }, a)) shouldBe listOf()
            }
        }

        context("fromList") {
            it("should take the first element of a large list repeatedly") {
                val stream = ListT.fromList(identity, (0 until 100_000).toList())

                observe(stream.take(1)) shouldBe listOf(0)
                observe(stream.take(1)) shouldBe listOf(0)
            }

            it("should replay the original values in order after the input changes") {
                val values = mutableListOf(3, null, 1)
                val stream = ListT.fromList(identity, values)
                values[0] = 4
                observe(stream.take(1)) shouldBe listOf(3)

                values.clear()
                observe(stream) shouldBe listOf(3, null, 1)
                observe(stream) shouldBe listOf(3, null, 1)
            }
        }

        context("take") {
            it("should collect a singleton after 100,000 take calls") {
                val base = object : IdentityMonadRec {}
                val stream = (1..100_000).fold(ListT.pure(base, 42)) { xs, _ -> xs.take(1) }

                observe(stream) shouldBe listOf(42)
            }

            it("should preserve limit scopes across 100,000 alternating take and concat calls") {
                val base = object : IdentityMonadRec {}
                val stream = (1..100_000).fold(ListT.pure(base, 0)) { xs, n ->
                    xs.take(1) concat ListT.pure(base, n)
                }

                observe(stream.take(1)) shouldBe listOf(0)
                observe(stream) shouldBe listOf(0, 100_000)
            }

            it("should skip unused right-hand steps inside and after a bounded read") {
                val base = object : IdentityMonadRec {}
                val unread = ListT.defer<Identity.T, Int>(base) { error("Unexpected step") }
                val prefix = (ListT.pure(base, 1) concat unread).take(1)
                val stream = (prefix concat ListT.fromList(base, listOf(2, 3))).take(2) concat unread

                observe(stream.take(2)) shouldBe listOf(1, 2)
            }

            it("should resume the outer limit when the inner stream ends early") {
                val base = object : IdentityMonadRec {}
                val empty = ListT.empty<Identity.T, Int>(base)
                val prefix = (ListT.pure(base, 1) concat empty).take(3)
                val stream = (prefix concat ListT.fromList(base, listOf(2, 3))).take(2)

                observe(stream concat ListT.pure(base, 4)) shouldBe listOf(1, 2, 4)
            }

            it("should keep the smallest limit without reading past it") {
                val unread = ListT.defer<Identity.T, Int>(identity) { error("Unexpected step") }
                val stream = ids(1, 2) concat unread

                val limited = (100_000 downTo 2).fold(stream) { xs, n -> xs.take(n) }

                observe(limited.take(3)) shouldBe observe(stream.take(2))
                observe(limited concat ids(3)) shouldBe listOf(1, 2, 3)
            }

            it("should leave the source unevaluated when any limit is zero") {
                val stream = ListT.defer<Identity.T, Int>(identity) { error("Unexpected step") }

                observe(stream.take(3).take(0).take(1)) shouldBe emptyList<Int>()
            }
        }

        context("streaming") {
            fun nats(n: Int): ListT<Identity.T, Int> = ListT.cons(identity, n, ListT.defer(identity) { nats(n + 1) })

            it("should take from an infinite stream") {
                observe(nats(0).take(3)) shouldBe listOf(0, 1, 2)
                observe((nats(0) bind { if (it % 2 == 0) ids(it) else ids() }).take(3)) shouldBe listOf(0, 2, 4)
            }

            it("should interleave effects with elements and stop early") {
                val log = mutableListOf<String>()
                val xs = ListT.fromList(io, listOf(1, 2, 3)) bind { x -> ListT.liftIO(object : IOMonadIO {}, IO { log += "run $x"; x * 10 }) }
                log shouldBe listOf()
                IO.narrow(xs.take(2).toList()).unsafeRun() shouldBe listOf(10, 20)
                log shouldBe listOf("run 1", "run 2")
            }

            it("should apply functions to every element") {
                observe(ids(1, 2) ap ids({ x: Int -> x + 1 }, { x: Int -> x * 10 })) shouldBe listOf(2, 3, 10, 20)
            }
        }

        context("defer") {
            val base = object : IdentityMonadRec {}

            fun countdown(n: Int, end: ListT<Identity.T, Int>): ListT<Identity.T, Int> =
                if (n == 0) end else ListT.defer(base) { countdown(n - 1, end) }

            it("should yield a value after 100,000 deferred steps") {
                observe(countdown(100_000, ListT.pure(base, 42))) shouldBe listOf(42)
            }

            it("should finish after 100,000 deferred steps ending in an empty stream") {
                observe(countdown(100_000, ListT.empty(base))) shouldBe emptyList<Int>()
            }

            it("should rebuild the requested prefix on each read and leave the tail untouched") {
                var calls = 0
                val stream = ListT.defer(base) {
                    ListT.cons(base, ++calls, ListT.defer(base) { error("Tail was forced") })
                }

                calls shouldBe 0
                observe(stream.take(1)) shouldBe listOf(1)
                observe(stream.take(1)) shouldBe listOf(2)
            }
        }

        context("concatenation") {
            val base = object : IdentityMonadRec {}

            it("should read the first element after 31 self-concatenations") {
                val stream = (1..31).fold(ListT.pure(base, 7)) { xs, _ -> xs concat xs }

                observe(stream.take(1)) shouldBe listOf(7)
            }

            it("should expand a large deferred stream before pending segments without overflow") {
                val shared = (1..30).fold(ListT.pure(base, 7)) { xs, _ -> xs concat xs }
                val stream = ListT.defer(base) { shared } concat shared

                observe(stream.take(2)) shouldBe listOf(7, 7)
            }

            it("should evaluate only the requested prefix when a large tail precedes pending segments") {
                val log = mutableListOf<Int>()
                fun tick(n: Int) = ListT.lift(io, IO { log += n; n })
                val tail = (1..29).fold(tick(1) concat tick(2)) { xs, _ -> xs concat xs }
                val pending = (1..30).fold(tick(3)) { xs, _ -> xs concat xs }
                val stream = ListT.cons(io, 0, tail) concat pending

                IO.narrow(stream.take(4).toList()).unsafeRun() shouldBe listOf(0, 1, 2, 1)
                log shouldBe listOf(1, 2, 1)
            }

            it("should take the first element after 100,000 concat calls") {
                val stream = (1..100_000).fold(ListT.pure(base, 0)) { acc, n ->
                    acc concat ListT.pure(base, n)
                }

                observe(stream.take(1)) shouldBe listOf(0)
            }

            it("should take the first element after 100,000 orElse calls") {
                val stream = (1..100_000).fold(ListT.pure(base, 0)) { acc, n ->
                    acc orElse ListT.pure(base, n)
                }

                observe(stream.take(1)) shouldBe listOf(0)
            }

            it("should skip deeply concatenated empty streams in order") {
                val empty = ListT.empty<Identity.T, Int>(base)
                val prefix = (1..100_000).fold(empty) { acc, _ -> acc concat empty }

                observe(prefix concat ListT.fromList(base, listOf(1, 2)) concat ListT.pure(base, 3)) shouldBe
                    listOf(1, 2, 3)
            }

            it("should build right-hand steps only when reached on each read") {
                val log = mutableListOf<Int>()
                fun deferred(n: Int): ListT<Identity.T, Int> = ListT.defer(base) {
                    log += n
                    ListT.pure(base, n)
                }
                val stream = (deferred(1) concat deferred(2)) orElse (deferred(3) concat deferred(4))

                log shouldBe emptyList<Int>()
                observe(stream.take(3)) shouldBe listOf(1, 2, 3)
                log shouldBe listOf(1, 2, 3)
                observe(stream) shouldBe listOf(1, 2, 3, 4)
                log shouldBe listOf(1, 2, 3, 1, 2, 3, 4)
            }
        }

        context("collection") {
            it("should collect a large finite stream over Identity in order") {
                val base: Monad<Identity.T> = object : IdentityMonadRec {}
                val values = (0 until 100_000).toList()
                Identity.narrow(ListT.fromList(base, values).toList()).value shouldBe values
            }

            it("should build the first step immediately and run effects in order with a lazy MonadRec") {
                val base = object : EvalMonadRec {}
                val log = mutableListOf<String>()
                fun step(value: Int, tail: ListT<Eval.T, Int>): ListT<Eval.T, Int> = ListT(base) {
                    log += "build $value"
                    Eval.later {
                        log += "run $value"
                        Maybe.Just(value to tail)
                    }
                }
                val result = Eval.narrow(step(1, step(2, ListT.empty(base))).toList())
                log shouldBe listOf("build 1")
                result.value shouldBe listOf(1, 2)
                log shouldBe listOf("build 1", "run 1", "build 2", "run 2")
            }

            fun branchingStream(base: Monad<ListK.T>): ListT<ListK.T, Int> {
                val tail = ListT(base) {
                    listKOf(Maybe.Just(2 to ListT.empty(base)), Maybe.Just(3 to ListT.fromList(base, listOf(4))))
                }
                return ListT(base) { listKOf(Maybe.Just(1 to tail), Maybe.None()) }
            }

            it("should collect independent branches with Monad") {
                val base = object : ListKMonad {}
                ListK.narrow(branchingStream(base).toList()).value shouldBe listOf(listOf(1, 2), listOf(1, 3, 4), emptyList())
            }

            it("should keep pending transformations independent across base branches") {
                val base = BranchingMonadRec
                val stream = (branchingStream(base) bind { ListT.fromList(base, listOf(it, -it)) }) fmap { it * 10 }

                ListK.narrow(stream.toList()).value shouldBe listOf(
                    listOf(10, -10, 20, -20), listOf(10, -10, 30, -30, 40, -40), emptyList()
                )
            }

            it("should collect independent branches with MonadRec") {
                ListK.narrow(branchingStream(BranchingMonadRec).toList()).value shouldBe
                    listOf(listOf(1, 2), listOf(1, 3, 4), emptyList())
            }
        }

        context("deep transformations with MonadRec") {
            val base = object : IdentityMonadRec {}

            it("should collect a singleton after 100,000 mappings") {
                val stream = (1..100_000).fold(ListT.pure(base, 0)) { xs, _ -> xs fmap { it + 1 } }

                observe(stream) shouldBe listOf(100_000)
            }

            it("should collect a singleton after 100,000 nonempty binds") {
                val stream = (1..100_000).fold(ListT.pure(base, 0)) { xs, _ ->
                    xs bind { ListT.pure(base, it + 1) }
                }

                observe(stream) shouldBe listOf(100_000)
            }

            it("should run only the effects needed for the first transformed result") {
                val log = mutableListOf<Int>()
                val eval = object : EvalMonadRec {}
                fun tick(n: Int) = ListT.defer(eval) { ListT.lift(eval, Eval.later { log += n; n }) }
                val source = (tick(1) concat tick(2)) fmap { it.toString() }
                val stream = (source bind { tick(it.toInt() * 10) concat tick(-1) }) fmap { it + 1 }

                log shouldBe emptyList<Int>()
                val first = Eval.narrow(stream.take(1).toList())
                log shouldBe emptyList<Int>()
                first.value shouldBe listOf(11)
                log shouldBe listOf(1, 10)
                Eval.narrow(stream.toList()).value shouldBe listOf(11, 0, 21, 0)
                log shouldBe listOf(1, 10, 1, 10, -1, 2, 20, -1)
            }
        }

        context("binding with MonadRec") {
            val base = object : IdentityMonadRec {}

            it("should skip 100,000 empty branches before yielding a value") {
                val source = ListT.fromList(base, (0..100_000).toList())
                val result = source bind { if (it == 100_000) ListT.pure(base, it) else ListT.empty(base) }

                observe(result.take(1)) shouldBe listOf(100_000)
            }

            it("should finish after 100,000 empty branches") {
                val source = ListT.fromList(base, (0 until 100_000).toList())

                observe(source bind { ListT.empty<Identity.T, Int>(base) }) shouldBe emptyList<Int>()
            }

            it("should leave both tails lazy after yielding a value") {
                val source = ListT.cons(base, 1, ListT.defer(base) { error("Source tail was forced") })
                val result = source bind { value ->
                    ListT.cons(base, value, ListT.defer(base) { error("Branch tail was forced") })
                }

                observe(result.take(1)) shouldBe listOf(1)
            }

            it("should finish each branch before advancing the source") {
                val source = ListT.fromList(base, listOf(1, 2, 3))
                val result = source bind { value ->
                    if (value == 2) ListT.empty(base) else ListT.fromList(base, listOf(value, -value))
                }

                observe(result) shouldBe listOf(1, -1, 3, -3)
            }
        }

        context("fx") {
            it("should enumerate combinations with replay") {
                val pairs = ListT.fx(identity) { Pair(ids(1, 2).bind(), ids("a", "b").bind()) }
                observe(pairs) shouldBe listOf(1 to "a", 1 to "b", 2 to "a", 2 to "b")
            }
        }
    }
})

internal object BranchingMonadRec : ListKMonad, MonadRec<ListK.T> {
    override fun <A, B> tailRecM(a: A, f: (A) -> K1<ListK.T, Either<A, B>>): ListK<B> {
        val pending = ArrayDeque<Iterator<Either<A, B>>>()
        pending.addLast(ListK.narrow(f(a)).value.iterator())
        return ListK(buildList {
            while (pending.isNotEmpty()) {
                val branch = pending.last()
                if (!branch.hasNext()) pending.removeLast()
                else when (val step = branch.next()) {
                    is Either.Left -> pending.addLast(ListK.narrow(f(step.value)).value.iterator())
                    is Either.Right -> add(step.value)
                }
            }
        })
    }
}
