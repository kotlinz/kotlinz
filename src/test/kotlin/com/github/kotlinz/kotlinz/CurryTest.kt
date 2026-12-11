package com.github.kotlinz.kotlinz

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class CurryTest : DescribeSpec({
  describe("Function currying and partial application") {
    it("should defer binary calls until both arguments are supplied") {
      val calls = mutableListOf<Pair<String, Int>>()
      val combine = { name: String, count: Int ->
        calls += name to count
        "$name:$count"
      }

      val partial = combine("partial")
      val curried = combine.curried()("curried")
      calls shouldBe emptyList()
      partial(2) shouldBe "partial:2"
      curried(3) shouldBe "curried:3"
      partial(4) shouldBe "partial:4"
      calls shouldBe listOf("partial" to 2, "curried" to 3, "partial" to 4)
    }

    it("should preserve argument order for arity three") {
      val collect = { a: Int, b: Int, c: Int -> listOf(a, b, c) }

      collect(1)(2, 3) shouldBe listOf(1, 2, 3)
      collect.curried()(1)(2)(3) shouldBe listOf(1, 2, 3)
    }

    it("should preserve argument order for arity four") {
      val collect = { a: Int, b: Int, c: Int, d: Int -> listOf(a, b, c, d) }

      collect(1)(2, 3, 4) shouldBe listOf(1, 2, 3, 4)
      collect.curried()(1)(2)(3)(4) shouldBe listOf(1, 2, 3, 4)
    }

    it("should preserve argument order for arity five") {
      val collect = { a: Int, b: Int, c: Int, d: Int, e: Int -> listOf(a, b, c, d, e) }

      collect(1)(2, 3, 4, 5) shouldBe listOf(1, 2, 3, 4, 5)
      collect.curried()(1)(2)(3)(4)(5) shouldBe listOf(1, 2, 3, 4, 5)
    }

    it("should preserve argument order for arity six") {
      val collect = { a: Int, b: Int, c: Int, d: Int, e: Int, f: Int -> listOf(a, b, c, d, e, f) }

      collect(1)(2, 3, 4, 5, 6) shouldBe listOf(1, 2, 3, 4, 5, 6)
      collect.curried()(1)(2)(3)(4)(5)(6) shouldBe listOf(1, 2, 3, 4, 5, 6)
    }

    it("should preserve argument order for arity seven") {
      val collect = { a: Int, b: Int, c: Int, d: Int, e: Int, f: Int, g: Int -> listOf(a, b, c, d, e, f, g) }

      collect(1)(2, 3, 4, 5, 6, 7) shouldBe listOf(1, 2, 3, 4, 5, 6, 7)
      collect.curried()(1)(2)(3)(4)(5)(6)(7) shouldBe listOf(1, 2, 3, 4, 5, 6, 7)
    }

    it("should preserve argument order for arity eight") {
      val collect = { a: Int, b: Int, c: Int, d: Int, e: Int, f: Int, g: Int, h: Int -> listOf(a, b, c, d, e, f, g, h) }

      collect(1)(2, 3, 4, 5, 6, 7, 8) shouldBe (1..8).toList()
      collect.curried()(1)(2)(3)(4)(5)(6)(7)(8) shouldBe (1..8).toList()
    }

    it("should preserve argument order for arity nine") {
      val collect = { a: Int, b: Int, c: Int, d: Int, e: Int, f: Int, g: Int, h: Int, i: Int ->
        listOf(a, b, c, d, e, f, g, h, i)
      }

      collect(1)(2, 3, 4, 5, 6, 7, 8, 9) shouldBe (1..9).toList()
      collect.curried()(1)(2)(3)(4)(5)(6)(7)(8)(9) shouldBe (1..9).toList()
    }
  }
})
