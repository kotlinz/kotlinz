package com.github.kotlinz.kotlinz.data.ior

import com.github.kotlinz.kotlinz.data.monoid.StringMonoid
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class IorFxTest : DescribeSpec({
    val warnings = SemigroupOf<String> { a, b -> "$a;$b" }
    val type = StringMonoid::class.java

    describe("Ior.fx") {
        it("unwinds nested finalizers once and keeps warnings in bind order") {
            val events = mutableListOf<String>()
            val result = Ior.fx(warnings) {
                try {
                    Ior.both("first", 1).bind()
                    try {
                        Ior.both("second", 2).bind()
                        Ior.left<String, Int>("stop").bind()
                        events += "continued"
                    } finally {
                        events += "inner"
                    }
                } finally {
                    events += "outer"
                }
            }
            result shouldBe Ior.left<String, Unit>("first;second;stop")
            events shouldBe listOf("inner", "outer")
        }

        it("runs the finalizer on a class-backed Left") {
            var cleanups = 0
            val result = Ior.fx(type) {
                try {
                    Ior.both(StringMonoid("warning"), 1).bind()
                    Ior.left<StringMonoid, Int>(StringMonoid("!")).bind()
                } finally {
                    cleanups++
                }
            }
            result shouldBe Ior.left<StringMonoid, Int>(StringMonoid("warning!"))
            cleanups shouldBe 1
        }

        it("keeps the first Left if cleanup binds more values") {
            val result = Ior.fx(warnings) {
                try {
                    Ior.left<String, Int>("stop").bind()
                } finally {
                    Ior.both("late", 1).bind()
                    Ior.left<String, Unit>("cleanup").bind()
                }
            }
            result shouldBe Ior.left<String, Int>("stop")
        }

        it("keeps only warnings before the first Left when the block catches the signal") {
            val result = Ior.fx(warnings) {
                Ior.both("first", 1).bind()
                Ior.both("second", 2).bind()
                try {
                    Ior.left<String, Int>("stop").bind()
                } catch (_: RuntimeException) {
                    Ior.both("late", 3).bind()
                }
            }
            result shouldBe Ior.left<String, Int>("first;second;stop")
        }

        it("propagates an exception raised during cleanup after a Left") {
            val failure = IllegalStateException("cleanup failed")
            val thrown = shouldThrow<IllegalStateException> {
                Ior.fx(warnings) {
                    try {
                        Ior.left<String, Int>("stop").bind()
                    } finally {
                        throw failure
                    }
                }
            }
            (thrown === failure) shouldBe true
        }

        it("runs the finalizer and returns Right when there are no warnings") {
            var cleanups = 0
            val result = Ior.fx(warnings) {
                try {
                    Ior.right<String, Int>(1).bind() + 1
                } finally {
                    cleanups++
                }
            }
            result shouldBe Ior.right<String, Int>(2)
            cleanups shouldBe 1
        }

        it("runs the finalizer and preserves class-backed warnings on success") {
            var cleanups = 0
            val result = Ior.fx(type) {
                try {
                    Ior.both(StringMonoid("warning"), 1).bind() + 1
                } finally {
                    cleanups++
                }
            }
            result shouldBe Ior.both(StringMonoid("warning"), 2)
            cleanups shouldBe 1
        }
    }
})
