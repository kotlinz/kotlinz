package com.github.kotlinz.kotlinz.data.validated

import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.data.semigroupof.SemigroupOf
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class ValidatedSelectiveOfTest : DescribeSpec({
    describe("Validated selection with a semigroup dictionary") {
        val errors = SemigroupOf<List<String>> { a, b -> a + b }
        val selective = ValidatedSelectiveOf(errors)
        val branchError = Validated.invalid<List<String>, String>(listOf("branch"))

        it("should apply the selected function after applicative composition") {
            val condition = Validated.liftA2<List<String>, Int, Int, Either<Int, String>>(errors) { a, b -> Either.Left(a + b) }
            val input = condition(selective.pure(1), selective.pure(2))
            Validated.select(errors, input, selective.pure { n: Int -> n.toString() }) shouldBe Validated.valid("3")
        }

        it("should skip an invalid function for a right value") {
            val function = Validated.invalid<List<String>, (Int) -> String>(listOf("function"))
            val condition = selective.pure<Either<Int, String>>(Either.Right("right"))
            Validated.select(errors, condition, function) shouldBe Validated.valid("right")
        }

        it("should return only the invalid condition error") {
            val condition = Validated.invalid<List<String>, Boolean>(listOf("condition"))
            selective.ifS(condition, branchError, branchError) shouldBe condition
        }

        it("should select the true branch") {
            val selected = selective.pure("true")
            selective.ifS(selective.pure(true), selected, branchError) shouldBe selected
        }

        it("should select the false branch") {
            val selected = selective.pure("false")
            selective.ifS(selective.pure(false), branchError, selected) shouldBe selected
        }

        it("should accumulate both applicative errors in function-first order") {
            val function = Validated.invalid<List<String>, (String) -> String>(listOf("function"))
            selective.ap(function, branchError) shouldBe Validated.invalid(listOf("function", "branch"))
        }
    }
})
