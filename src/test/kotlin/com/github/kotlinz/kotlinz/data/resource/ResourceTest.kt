package com.github.kotlinz.kotlinz.data.resource

import com.github.kotlinz.kotlinz.data.io.IO
import com.github.kotlinz.kotlinz.law.ObservedMonadLaw
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ResourceTest : DescribeSpec({
    describe("Resource") {
        val log = mutableListOf<String>()
        fun tracked(name: String): Resource<String> =
            Resource.make(IO { log += "acquire $name"; name }) { IO { log += "release $it" } }
        fun failing(name: String): Resource<String> = Resource.make(IO { throw IllegalStateException(name) }) { IO {} }

        beforeEach { log.clear() }

        context("as Monad") {
            val law = ObservedMonadLaw(object : ResourceMonad {}) { r ->
                Resource.narrow(r).use { IO.pure(it) }.unsafeRun() to log.toList().also { log.clear() }
            }
            val f = { x: String -> tracked(x + "f") }
            val g = { x: String -> tracked(x + "g") fmap { it.length.toString() } }

            it("should satisfy laws") { law.assertSatisfyingMonadLaw("a", tracked("a"), f, g) }
            it("should satisfy laws with pure") { law.assertSatisfyingMonadLaw("a", Resource.pure("a"), f, g) }
        }

        context("use") {
            it("should acquire, use and release") {
                tracked("a").use { a -> IO { log += "use $a"; a.length } }.unsafeRun() shouldBe 1
                log shouldBe listOf("acquire a", "use a", "release a")
            }

            it("should release even when use fails") {
                shouldThrow<IllegalStateException> { tracked("a").use<Int> { IO { throw IllegalStateException() } }.unsafeRun() }
                log shouldBe listOf("acquire a", "release a")
            }

            it("should attach a failing release as suppressed") {
                val r = Resource.make(IO.pure(1)) { IO { throw IllegalArgumentException("release") } }
                val e = shouldThrow<IllegalStateException> { r.use<Int> { IO { throw IllegalStateException("use") } }.unsafeRun() }
                e.suppressed.map { it.message } shouldBe listOf("release")
            }

            it("should propagate a throwing release callback after successful use") {
                val releaseFailure = IllegalArgumentException("release")
                val resource = Resource.make(IO.pure(Unit)) { throw releaseFailure }

                val error = shouldThrow<IllegalArgumentException> {
                    resource.use { IO { log += "use" } }.unsafeRun()
                }
                error shouldBe releaseFailure
                log shouldBe listOf("use")
            }

            it("should suppress a throwing release callback when use fails") {
                val useFailure = IllegalStateException("use")
                val releaseFailure = IllegalArgumentException("release")
                val resource = Resource.make(IO.pure(Unit)) { throw releaseFailure }

                val error = shouldThrow<IllegalStateException> {
                    resource.use<Unit> { IO { throw useFailure } }.unsafeRun()
                }
                error shouldBe useFailure
                error.suppressed.toList() shouldBe listOf(releaseFailure)
            }

            it("should be lazy and rerunnable") {
                val program = tracked("a").use { IO.pure(it) }
                log shouldBe listOf()
                program.unsafeRun()
                program.unsafeRun()
                log.size shouldBe 4
            }
        }

        context("composition") {
            it("should release exactly once when fmap throws and suppress a release failure") {
                val mappingFailure = IllegalStateException("map")
                val releaseFailure = IllegalArgumentException("release")
                val resource = Resource.make(IO.pure("a")) { name ->
                    IO { log += "release $name"; throw releaseFailure }
                }
                val program = resource.fmap<String> { throw mappingFailure }

                val error = shouldThrow<IllegalStateException> { program.use { IO.pure(it) }.unsafeRun() }
                (error === mappingFailure) shouldBe true
                error.suppressed.toList() shouldBe listOf(releaseFailure)
                log shouldBe listOf("release a")
            }

            it("should invoke release callbacks in reverse order of acquisition") {
                fun resource(name: String): Resource<String> =
                    Resource.make(IO { log += "acquire $name"; name }) {
                        log += "callback $it"
                        IO { log += "release $it" }
                    }

                val both = resource("a") bind { a -> resource("b") fmap { b -> a + b } }
                both.use { IO { log += "use $it" } }.unsafeRun()
                log shouldBe listOf("acquire a", "acquire b", "use ab", "callback b", "release b", "callback a", "release a")
            }

            it("should release acquired resources when a later acquisition fails") {
                val program = tracked("a") bind { tracked("b") } bind { failing("c") }
                shouldThrow<IllegalStateException> { program.use { IO.pure(it) }.unsafeRun() }.message shouldBe "c"
                log shouldBe listOf("acquire a", "acquire b", "release b", "release a")
            }

            it("should preserve a failed acquisition when releasing an acquired resource also fails") {
                val acquired = Resource.make(IO { log += "acquire a"; "a" }) {
                    IO { log += "release a"; throw IllegalArgumentException("release a") }
                }
                val program = acquired bind { failing("acquire b") }

                val error = shouldThrow<IllegalStateException> {
                    program.use { IO { log += "use $it" } }.unsafeRun()
                }
                error.message shouldBe "acquire b"
                error.suppressed.map { it.message } shouldBe listOf("release a")
                log shouldBe listOf("acquire a", "release a")
            }

            it("should preserve the acquisition exception when release throws the same instance") {
                val failure = IllegalStateException("acquire b")
                val acquired = Resource.make(IO.pure("a")) { IO { throw failure } }
                val program = acquired bind { Resource.liftIO(IO<String> { throw failure }) }

                val error = shouldThrow<IllegalStateException> { program.use { IO.pure(it) }.unsafeRun() }
                (error === failure) shouldBe true
                error.suppressed.toList() shouldBe emptyList<Throwable>()
            }

            it("should run every release even when one fails") {
                val broken = Resource.make(IO.pure("x")) { IO { log += "release x"; throw IllegalStateException("x") } }
                val program = tracked("a") bind { broken } bind { tracked("b") }
                shouldThrow<IllegalStateException> { program.use { IO.pure(it) }.unsafeRun() }
                log shouldBe listOf("acquire a", "acquire b", "release b", "release x", "release a")
            }

            it("should acquire the function first with ap") {
                val r = tracked("b") ap (tracked("a") fmap { a -> { b: String -> a + b } })
                r.use { IO.pure(it) }.unsafeRun() shouldBe "ab"
                log shouldBe listOf("acquire a", "acquire b", "release b", "release a")
            }

            it("should release both resources in reverse order when the function throws with ap") {
                val applicationFailure = IllegalStateException("apply")
                val argumentReleaseFailure = IllegalArgumentException("release argument")
                val functionReleaseFailure = IllegalArgumentException("release function")
                val function = Resource.make(IO {
                    log += "acquire function"
                    val apply: (String) -> String = { throw applicationFailure }
                    apply
                }) { IO { log += "release function"; throw functionReleaseFailure } }
                val argument = Resource.make(IO { log += "acquire argument"; "a" }) {
                    IO { log += "release argument"; throw argumentReleaseFailure }
                }

                val error = shouldThrow<IllegalStateException> { (argument ap function).use { IO.pure(it) }.unsafeRun() }
                (error === applicationFailure) shouldBe true
                error.suppressed.toList() shouldBe listOf(argumentReleaseFailure, functionReleaseFailure)
                log shouldBe listOf("acquire function", "acquire argument", "release argument", "release function")
            }

            it("should not release lifted IO values") {
                Resource.liftIO(IO { 1 }).use { IO.pure(it + 1) }.unsafeRun() shouldBe 2
            }
        }

        context("deep composition") {
            val depth = 100_000

            fun verifyBoth(program: Resource<Int>) {
                program.use { IO.pure(it) }.unsafeRun() shouldBe depth
                val (value, release) = program.allocate.unsafeRun()
                value shouldBe depth
                release.unsafeRun()
            }

            it("should evaluate deep bind chains through use and allocate") {
                verifyBoth((1..depth).fold(Resource.pure(0)) { acc, _ -> acc bind { Resource.pure(it + 1) } })
            }

            it("should evaluate nested fx blocks through use and allocate") {
                verifyBoth((1..depth).fold(Resource.pure(0)) { previous, _ ->
                    Resource.fx { previous.bind() + 1 }
                })
            }

            it("should evaluate deep fmap chains through use and allocate") {
                verifyBoth((1..depth).fold(Resource.pure(0)) { acc, _ -> acc fmap { it + 1 } })
            }

            it("should evaluate deep ap chains through use and allocate") {
                val increment = Resource.pure<(Int) -> Int> { it + 1 }
                verifyBoth((1..depth).fold(Resource.pure(0)) { acc, _ -> acc ap increment })
            }

            listOf("use", "allocate").forEach { operation ->
                it("should release each nested fx acquisition once in reverse order during $operation") {
                    val released = mutableListOf<Int>()
                    val program = (1..depth).fold(Resource.pure(0)) { previous, index ->
                        Resource.fx {
                            val value = previous.bind()
                            Resource.make(IO.pure(index)) { IO { released += it } }.bind()
                            value + 1
                        }
                    }

                    if (operation == "use") {
                        program.use { IO { released.isEmpty() shouldBe true } }.unsafeRun()
                    } else {
                        val (_, release) = program.allocate.unsafeRun()
                        released.isEmpty() shouldBe true
                        release.unsafeRun()
                    }
                    released shouldBe (depth downTo 1).toList()
                }

                it("should release in reverse order after a late acquisition fails during $operation") {
                    val releaseFailures = listOf("a", "b").map(::IllegalArgumentException)
                    val acquisitionFailure = IllegalStateException("acquire c")
                    val acquired = releaseFailures.fold(Resource.pure(Unit)) { acc, failure ->
                        acc bind {
                            Resource.make(IO { log += "acquire ${failure.message}" }) {
                                IO { log += "release ${failure.message}"; throw failure }
                            }
                        }
                    }
                    val deep = (1..depth).fold(acquired fmap { 0 }) { acc, _ -> acc fmap { it + 1 } }
                    val program = deep bind {
                        Resource.liftIO(IO<Unit> { log += "acquire c"; throw acquisitionFailure })
                    }

                    val action = if (operation == "use") program.use { IO { log += "use" } } else program.allocate
                    val error = shouldThrow<IllegalStateException> { action.unsafeRun() }
                    error shouldBe acquisitionFailure
                    error.suppressed.toList() shouldBe releaseFailures.asReversed()
                    releaseFailures.forEach { it.suppressed.toList() shouldBe emptyList<Throwable>() }
                    log shouldBe listOf("acquire a", "acquire b", "acquire c", "release b", "release a")
                }
            }
        }

        context("cleanup diagnostics") {
            fun failingRelease(failure: IllegalStateException): Resource<String> =
                Resource.make(IO.pure(failure.message.orEmpty())) { name ->
                    IO { log += "release $name"; throw failure }
                }

            fun grouped(releases: List<IllegalStateException>, leftGrouped: Boolean): Resource<String> {
                val (a, b, c) = releases.map(::failingRelease)
                return if (leftGrouped) (a bind { b }) bind { c } else a bind { b bind { c } }
            }

            it("should defer composed cleanup until the allocated release action runs") {
                val releases = listOf("a", "b", "c").map(::IllegalStateException)
                val (value, release) = grouped(releases, leftGrouped = true).allocate.unsafeRun()
                value shouldBe "c"
                log shouldBe emptyList<String>()

                val error = shouldThrow<IllegalStateException> { release.unsafeRun() }
                error shouldBe releases[2]
                error.suppressed.toList() shouldBe listOf(releases[1], releases[0])
                log shouldBe listOf("release c", "release b", "release a")
            }

            listOf(true, false).forEach { leftGrouped ->
                val grouping = if (leftGrouped) "left-grouped" else "right-grouped"

                it("should report flat release failures after successful $grouping use") {
                    val releases = listOf("a", "b", "c").map(::IllegalStateException)
                    val program = grouped(releases, leftGrouped)

                    val error = shouldThrow<IllegalStateException> { program.use { IO.pure(Unit) }.unsafeRun() }
                    error shouldBe releases[2]
                    error.suppressed.toList() shouldBe listOf(releases[1], releases[0])
                    releases.take(2).forEach { it.suppressed.toList() shouldBe emptyList<Throwable>() }
                    log shouldBe listOf("release c", "release b", "release a")
                }

                it("should suppress each release failure after a failed $grouping use") {
                    val releases = listOf("a", "b", "c").map(::IllegalStateException)
                    val useFailure = IllegalStateException("use")
                    val program = grouped(releases, leftGrouped)

                    val error = shouldThrow<IllegalStateException> { program.use<Unit> { throw useFailure }.unsafeRun() }
                    error shouldBe useFailure
                    error.suppressed.toList() shouldBe releases.asReversed()
                    releases.forEach { it.suppressed.toList() shouldBe emptyList<Throwable>() }
                    log shouldBe listOf("release c", "release b", "release a")
                }

                it("should suppress each release failure after a later $grouping acquisition fails") {
                    val releases = listOf("a", "b", "c").map(::IllegalStateException)
                    val acquisitionFailure = IllegalStateException("acquire")
                    val program = grouped(releases, leftGrouped) bind {
                        Resource.liftIO(IO<String> { throw acquisitionFailure })
                    }

                    val error = shouldThrow<IllegalStateException> { program.allocate.unsafeRun() }
                    error shouldBe acquisitionFailure
                    error.suppressed.toList() shouldBe releases.asReversed()
                    releases.forEach { it.suppressed.toList() shouldBe emptyList<Throwable>() }
                    log shouldBe listOf("release c", "release b", "release a")
                }
            }
        }

        context("fx") {
            listOf("use", "allocate").forEach { operation ->
                fun <A> run(program: Resource<A>): A = if (operation == "use") {
                    program.use { IO.pure(it) }.unsafeRun()
                } else {
                    val (value, release) = program.allocate.unsafeRun()
                    release.unsafeRun()
                    value
                }

                it("should catch an acquisition failure and run finally during $operation") {
                    val program = Resource.fx {
                        log += "start fx"
                        tracked("a").bind()
                        try {
                            Resource.liftIO(IO<Int> { log += "acquire b"; error("acquire") }).bind()
                        } catch (_: IllegalStateException) {
                            log += "recover"
                            Resource.liftIO(IO { 42 }).bind()
                        } finally {
                            log += "finally"
                        }
                    }

                    log shouldBe emptyList<String>()
                    run(program) shouldBe 42
                    log shouldBe listOf("start fx", "acquire a", "acquire b", "recover", "finally", "release a")
                }

                it("should reacquire an exclusive resource after a failed composite bind during $operation") {
                    var held = false
                    val lock = Resource.make(IO { check(!held); held = true }) {
                        IO { held = false; log += "unlock" }
                    }
                    val broken = lock bind { Resource.liftIO(IO<Int> { error("failed") }) }
                    val program = Resource.fx {
                        tracked("outer").bind()
                        try {
                            broken.bind()
                        } catch (_: IllegalStateException) {
                            log += "recover"
                            lock.bind()
                            42
                        }
                    }

                    run(program) shouldBe 42
                    held shouldBe false
                    log shouldBe listOf("acquire outer", "unlock", "recover", "unlock", "release outer")
                }

                it("should suppress rollback failures in reverse order before recovery during $operation") {
                    val failure = IllegalStateException("acquire")
                    val releases = listOf("a", "b").map(::IllegalArgumentException)
                    val (a, b) = releases.map { error ->
                        Resource.make(IO.pure(Unit)) { IO { log += "release ${error.message}"; throw error } }
                    }
                    val broken = a bind { b } bind { Resource.liftIO(IO<Int> { throw failure }) }
                    val program = Resource.fx {
                        try {
                            broken.bind()
                        } catch (error: IllegalStateException) {
                            (error === failure) shouldBe true
                            error.suppressed.toList() shouldBe releases.asReversed()
                            42
                        }
                    }

                    run(program) shouldBe 42
                    log shouldBe listOf("release b", "release a")
                }

                it("should roll back nested fx binds before recovery during $operation") {
                    val failure = IllegalStateException("acquire")
                    val releases = listOf("a", "b").map(::IllegalArgumentException)
                    val broken = releases.asReversed().fold(Resource.liftIO(IO<Int> { throw failure })) { inner, error ->
                        Resource.fx {
                            Resource.make(IO.pure(Unit)) { IO { log += "release ${error.message}"; throw error } }.bind()
                            (inner fmap { it + 1 }).bind()
                        }
                    }
                    val program = Resource.fx {
                        tracked("outer").bind()
                        try {
                            broken.bind()
                        } catch (error: IllegalStateException) {
                            (error === failure) shouldBe true
                            error.suppressed.toList() shouldBe releases.asReversed()
                            log += "recover"
                            Resource.pure(42).bind()
                        }
                    }

                    run(program) shouldBe 42
                    log shouldBe listOf("acquire outer", "release b", "release a", "recover", "release outer")
                }

                it("should run finally and release in reverse order after an uncaught failure during $operation") {
                    val acquisitionFailure = IllegalStateException("acquire c")
                    val releaseFailure = IllegalArgumentException("release b")
                    val brokenRelease = Resource.make(IO { log += "acquire b" }) {
                        IO { log += "release b"; throw releaseFailure }
                    }
                    val program = Resource.fx {
                        tracked("a").bind()
                        brokenRelease.bind()
                        try {
                            Resource.liftIO(IO<Int> { throw acquisitionFailure }).bind()
                        } finally {
                            log += "finally"
                        }
                    }

                    val error = shouldThrow<IllegalStateException> { run(program) }
                    error shouldBe acquisitionFailure
                    error.suppressed.toList() shouldBe listOf(releaseFailure)
                    log shouldBe listOf("acquire a", "acquire b", "finally", "release b", "release a")
                }

                it("should compose resources and release them in reverse order during $operation") {
                    val program = Resource.fx {
                        val a = tracked("a").bind()
                        val b = tracked("b").bind()
                        a + b
                    }
                    val events = listOf("acquire a", "acquire b", "release b", "release a")
                    run(program) shouldBe "ab"
                    log shouldBe events
                    run(program) shouldBe "ab"
                    log shouldBe events + events
                }
            }
        }
    }
})
