package com.github.kotlinz.kotlinz.data.function

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class Function1ReaderTest : DescribeSpec({
    describe("Function1 as a reader") {
        val length = Function1 { input: String -> input.length }

        it("should ignore the input in pure and transform only the result in fmap") {
            val constant = Function1.pure<String, Int>(42)
            val mapped = constant fmap { "answer=$it" }

            mapped("") shouldBe "answer=42"
            mapped("abc") shouldBe "answer=42"
        }

        it("should supply the same input to both sides of ap") {
            val format = Function1 { input: String -> { size: Int -> "$input ($size)" } }

            (length ap format)("hello") shouldBe "hello (5)"
        }

        it("should reuse the current input in both layers of join and bind") {
            val format = { size: Int -> Function1 { input: String -> "$size:$input" } }
            val joined = Function1.join(length fmap format)
            val bound = length bind format

            listOf(joined, bound).forEach { reader ->
                reader("abc") shouldBe "3:abc"
                reader("x") shouldBe "1:x"
            }
        }

        it("should transform the current result with liftM") {
            val lifted = Function1.narrow(Function1.liftM<String, Int, Boolean> { it > 0 }(length))

            lifted("") shouldBe false
            lifted("abc") shouldBe true
        }

        it("should preserve argument positions and share the input with liftM2") {
            val first = Function1 { input: String -> input.first() }
            val pair = Function1.liftM2<String, Char, Int, Pair<Char, Int>> { char, size -> char to size }

            Function1.narrow(pair(first, length))("abc") shouldBe ('a' to 3)
        }

        it("should defer liftM3 arguments and evaluate them left to right") {
            val calls = mutableListOf<String>()
            fun part(name: String) = Function1 { input: Int ->
                calls += name
                "$name$input"
            }
            val combine = Function1.liftM3<Int, String, String, String, String> { a, b, c -> "$a/$b/$c" }
            val lifted = Function1.narrow(combine(part("a"), part("b"), part("c")))

            calls shouldBe emptyList()
            lifted(7) shouldBe "a7/b7/c7"
            calls shouldBe listOf("a", "b", "c")
        }

        it("should propagate a liftM3 argument failure without evaluating later functions") {
            val failure = IllegalArgumentException("invalid input")
            val invalid = Function1<String, Int> { throw failure }
            val unused = Function1<String, Int> { error("Unexpected third argument") }
            val combine = Function1.liftM3<String, Int, Int, Int, Int> { _, _, _ -> error("Unexpected combination") }
            val lifted = Function1.narrow(combine(length, invalid, unused))

            shouldThrow<IllegalArgumentException> { lifted("abc") } shouldBe failure
        }
    }
})
