package com.github.kotlinz.kotlinz.syntax

import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.data.eithert.EitherT
import com.github.kotlinz.kotlinz.data.identity.Identity
import com.github.kotlinz.kotlinz.data.identity.IdentityMonad
import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.data.io.IOMonad
import com.github.kotlinz.kotlinz.data.ior.Ior
import com.github.kotlinz.kotlinz.data.iort.IorT
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeMonad
import com.github.kotlinz.kotlinz.data.maybet.MaybeT
import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class TransformerFxFinalizerTest : DescribeSpec({
    val identity = object : IdentityMonad {}
    val io = object : IOMonad {}
    val type = StringMonoid::class.java
    val warnings = SemigroupOf<String> { a, b -> "$a;$b" }

    describe("fx over Identity") {
        it("unwinds nested finalizers on None") {
            val events = mutableListOf<String>()
            val result = MaybeT.fx(identity) {
                events.record { MaybeT.none<Identity.T, Int>(identity).bind() }
            }
            result.run shouldBe Identity(Maybe.None<Int>())
            events shouldBe listOf("inner", "outer")
        }

        it("unwinds on Left and retains the EitherT error") {
            val events = mutableListOf<String>()
            val result = EitherT.fx<Identity.T, String, Int>(identity) {
                events.record { EitherT.raiseError<Identity.T, String, Int>(identity, "stop").bind() }
            }
            result.run shouldBe Identity(Either.Left<String, Int>("stop"))
            events shouldBe listOf("inner", "outer")
        }

        it("propagates a failure thrown by a finalizer") {
            val failure = IllegalStateException("cleanup")
            shouldThrow<IllegalStateException> {
                MaybeT.fx(identity) {
                    try {
                        MaybeT.none<Identity.T, Int>(identity).bind()
                    } finally {
                        throw failure
                    }
                }
            } shouldBe failure
        }

        it("accumulates IorT warnings from successful finalizers") {
            val result = IorT.fx(identity, warnings) {
                try {
                    IorT.both(identity, warnings, "before", 1).bind()
                } finally {
                    IorT.both(identity, warnings, "cleanup", Unit).bind()
                }
            }
            result.run shouldBe Identity(Ior.Both("before;cleanup", 1))
        }

        it("retains class-backed IorT warnings when unwinding") {
            val events = mutableListOf<String>()
            val result = IorT.fx(identity, type) {
                IorT.both(identity, type, StringMonoid("warn;"), Unit).bind()
                try {
                    events.record { IorT.raiseError<Identity.T, StringMonoid, Int>(identity, type, StringMonoid("stop")).bind() }
                } finally {
                    events.add(IorT.both(identity, type, StringMonoid("cleanup;"), "cleanup").bind())
                }
            }
            result.run shouldBe Identity(Ior.Left<StringMonoid, Int>(StringMonoid("warn;stop")))
            events shouldBe listOf("inner", "outer", "cleanup")
        }

        it("retains dictionary-backed IorT warnings when unwinding") {
            val events = mutableListOf<String>()
            val result = IorT.fx(identity, warnings) {
                IorT.both(identity, warnings, "before", Unit).bind()
                try {
                    events.record { IorT.raiseError<Identity.T, String, Int>(identity, warnings, "stop").bind() }
                } finally {
                    events.add(IorT.both(identity, warnings, "cleanup", "cleanup").bind())
                }
            }
            result.run shouldBe Identity(Ior.Left<String, Int>("before;stop"))
            events shouldBe listOf("inner", "outer", "cleanup")
        }
    }

    describe("fx over Maybe") {
        it("leaves the block suspended when the base monad skips its callback") {
            val maybe = object : MaybeMonad {}
            val events = mutableListOf<String>()
            val result = MaybeT.fx(maybe) {
                events.add("started")
                events.record { MaybeT.lift(maybe, Maybe.None<Int>()).bind() }
            }
            result.run shouldBe Maybe.None<Maybe<Int>>()
            events shouldBe listOf("started")
        }
    }

    describe("fx over IO") {
        it("defers cleanup until each run of MaybeT") {
            val events = mutableListOf<String>()
            val program = MaybeT.fx(io) {
                try {
                    MaybeT(io, IO {
                        events.add("none")
                        Maybe.None<Int>()
                    }).bind().also { events.add("continued") }
                } finally {
                    MaybeT.lift(io, IO { events.add("cleanup") }).bind()
                }
            }
            events.checkRuns(IO.narrow(program.run), Maybe.None<Int>(), listOf("none", "cleanup"))
        }

        it("defers cleanup until each run of EitherT") {
            val events = mutableListOf<String>()
            val program = EitherT.fx<IO.T, String, Int>(io) {
                events.record { EitherT.raiseError<IO.T, String, Int>(io, "stop").bind() }
            }
            events.checkRuns(IO.narrow(program.run), Either.Left<String, Int>("stop"))
        }

        it("retains the first dictionary-backed IorT failure and preceding warnings on each run") {
            val events = mutableListOf<String>()
            val program = IorT.fx(io, warnings) {
                IorT.both(io, warnings, "first", Unit).bind()
                IorT.both(io, warnings, "second", Unit).bind()
                try {
                    events.record { IorT.raiseError<IO.T, String, Int>(io, warnings, "stop").bind() }
                } finally {
                    IorT(io, warnings, IO {
                        events.add("cleanup")
                        Ior.both("cleanup", Unit)
                    }).bind()
                    IorT.raiseError<IO.T, String, Unit>(io, warnings, "later").bind()
                }
            }
            events.checkRuns(IO.narrow(program.run), Ior.Left<String, Int>("first;second;stop"), listOf("inner", "outer", "cleanup"))
        }

        it("retains the first class-backed IorT failure and preceding warnings on each run") {
            val events = mutableListOf<String>()
            val program = IorT.fx(io, type) {
                IorT(io, type, IO {
                    events.add("first")
                    Ior.both(StringMonoid("first;"), Unit)
                }).bind()
                IorT.both(io, type, StringMonoid("second;"), Unit).bind()
                try {
                    events.record { IorT.raiseError<IO.T, StringMonoid, Int>(io, type, StringMonoid("stop")).bind() }
                } finally {
                    events.add(IorT.both(io, type, StringMonoid("cleanup;"), "cleanup").bind())
                    IorT.raiseError<IO.T, StringMonoid, Unit>(io, type, StringMonoid("later")).bind()
                }
            }
            val expected = Ior.Left<StringMonoid, Int>(StringMonoid("first;second;stop"))
            events.checkRuns(IO.narrow(program.run), expected, listOf("first", "inner", "outer", "cleanup"))
        }
    }
})

private inline fun MutableList<String>.record(bind: () -> Int): Int = try {
    try {
        bind().also { add("continued") }
    } finally {
        add("inner")
    }
} finally {
    add("outer")
}

private fun <A> List<String>.checkRuns(program: IO<A>, expected: A, events: List<String> = listOf("inner", "outer")) {
    this shouldBe emptyList<String>()
    program.unsafeRun() shouldBe expected
    this shouldBe events
    program.unsafeRun() shouldBe expected
    this shouldBe events + events
}
