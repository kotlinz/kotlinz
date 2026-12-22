package com.github.kotlinz.kotlinz.data.reader

import com.github.kotlinz.kotlinz.law.MonadReaderLaw
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ReaderMonadReaderTest : DescribeSpec({
    describe("Reader") {
        val monad = object : ReaderMonadReader<Int> {}

        context("as MonadReader") {
            val law = MonadReaderLaw(monad) { (it as Reader<Int, *>).run(3) }
            it("should satisfy laws") {
                law.assertSatisfyingMonadReaderLaw(Reader<Int, Int> { it * 10 }, { it + 1 }, { it * 2 })
            }
        }

        context("with primitives") {
            it("should ask the environment") {
                val expected = monad.ask().run(42)
                expected shouldBe 42
                Reader.ask<Int>().run(42) shouldBe expected
                ask<Int>().run(42) shouldBe expected
            }

            it("should project the environment with reader") {
                Reader.reader<String, Int> { it.length }.run("kotlinz") shouldBe 7
            }

            it("should modify the environment with local") {
                val read = Reader.reader<Int, String> { "value=$it" }
                val double: (Int) -> Int = { it * 2 }
                val expected = monad.local(double, read).run(21)
                expected shouldBe "value=42"
                read.local(double).run(21) shouldBe expected
            }

            it("should transform the environment once per run of local") {
                var calls = 0
                val scoped = Reader.ask<Int>().local {
                    calls++
                    it + 1
                }

                calls shouldBe 0
                scoped.run(3) shouldBe 4
                calls shouldBe 1
                scoped.run(5) shouldBe 6
                calls shouldBe 2
            }

            it("should scope the modified environment to the wrapped computation") {
                val read = Reader.ask<Int>()
                val scoped = (read bind { first -> read fmap { second -> first to second } })
                    .local { it * 2 }
                val program = scoped bind { inside -> read fmap { outside -> inside to outside } }

                program.run(3) shouldBe ((6 to 6) to 3)
                program.run(5) shouldBe ((10 to 10) to 5)
            }
        }
    }
})
