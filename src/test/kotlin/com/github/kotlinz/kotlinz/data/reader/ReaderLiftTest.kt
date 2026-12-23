package com.github.kotlinz.kotlinz.data.reader

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ReaderLiftTest : DescribeSpec({
    describe("Reader lifting") {
        val length = Reader.reader<String, Int> { it.length }

        it("should transform the result for each environment with liftA and liftM") {
            val label = { n: Int -> "length=$n" }
            val applicative = Reader.liftA<String, Int, String>(label)(length)
            val monadic = Reader.narrow(Reader.liftM<String, Int, String>(label)(length))

            applicative.run("abc") shouldBe "length=3"
            monadic.run("abc") shouldBe "length=3"
            applicative.run("") shouldBe "length=0"
            monadic.run("") shouldBe "length=0"
        }

        it("should keep a local environment change scoped to one argument with liftA2 and liftM2") {
            val read = Reader.ask<String>()
            val reversed = read.local { it.reversed() }
            val combine = { a: String, b: String -> "$a/$b" }
            val liftA2 = Reader.liftA2<String, String, String, String>(combine)
            val liftM2 = Reader.liftM2<String, String, String, String>(combine)

            liftA2(reversed, read).run("abc") shouldBe "cba/abc"
            Reader.narrow(liftM2(reversed, read)).run("abc") shouldBe "cba/abc"
        }

        it("should combine three projections of the same environment in argument order with liftA3 and liftM3") {
            val first = Reader.reader<String, Char> { it.first() }
            val last = Reader.reader<String, Char> { it.last() }
            val summarize = { a: Char, n: Int, b: Char -> "$a$n$b" }
            val liftA3 = Reader.liftA3<String, Char, Int, Char, String>(summarize)
            val liftM3 = Reader.liftM3<String, Char, Int, Char, String>(summarize)

            liftA3(first, length, last).run("kotlinz") shouldBe "k7z"
            Reader.narrow(liftM3(first, length, last)).run("kotlinz") shouldBe "k7z"
        }
    }
})
