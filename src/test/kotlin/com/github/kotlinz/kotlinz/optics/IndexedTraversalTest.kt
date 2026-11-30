package com.github.kotlinz.kotlinz.optics

import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeApplicative
import com.github.kotlinz.kotlinz.data.monoid.ListMonoid
import com.github.kotlinz.kotlinz.data.validated.Validated
import com.github.kotlinz.kotlinz.data.validated.ValidatedApplicative
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

private data class Line<A>(val name: String, val price: A)
private data class Order<A>(val id: Int, val lines: List<Line<A>>)

class IndexedTraversalTest : DescribeSpec({
  val each = IndexedTraversal.list<Int, String>()
  val eachK = IndexedTraversal.listK<Int, String>()
  val maybe = object : MaybeApplicative {}

  describe("IndexedTraversal") {
    it("should return empty results without invoking the callback for empty lists") {
      each.getAll(emptyList()) shouldBe emptyList()
      eachK.getAll(listKOf()) shouldBe emptyList()
      each.traverseOf(maybe, { _, _ -> error("Unexpected focus") }, emptyList()) shouldBe Maybe.Just(emptyList<String>())
      eachK.traverseOf(maybe, { _, _ -> error("Unexpected focus") }, listKOf()) shouldBe Maybe.Just(listKOf<String>())
    }

    it("should collect zero-based positions and visit duplicate values in source order") {
      val values = listOf(7, 7, 3)
      each.getAll(values) shouldBe listOf(0 to 7, 1 to 7, 2 to 3)
      eachK.getAll(listKOf(7, 7, 3)) shouldBe each.getAll(values)
      val visited = mutableListOf<Pair<Int, Int>>()
      each.traverseOf(maybe, { index, value ->
        visited.add(index to value)
        Maybe.Just("$index:$value")
      }, values) shouldBe Maybe.Just(listOf("0:7", "1:7", "2:3"))
      visited shouldBe each.getAll(values)
      eachK.modify { index, value -> "$index:$value" }(listKOf(7, 7, 3)) shouldBe listKOf("0:7", "1:7", "2:3")
    }

    it("should agree with ordinary traversal when the callback ignores the index") {
      val convert = { n: Int -> "#$n" }
      val validate = { n: Int -> if (n > 0) Maybe.Just(convert(n)) else Maybe.None() }
      val ordinary = Traversal.list<Int, String>()
      val ordinaryK = Traversal.listK<Int, String>()
      each.modify { _, n -> convert(n) }(listOf(3, 5)) shouldBe ordinary.modify(convert)(listOf(3, 5))
      eachK.traverseOf(maybe, { _, n -> validate(n) }, listKOf(3, 5)) shouldBe
        ordinaryK.traverseOf(maybe, validate, listKOf(3, 5))
      each.traverseOf(maybe, { _, n -> validate(n) }, listOf(3, -5)) shouldBe
        ordinary.traverseOf(maybe, validate, listOf(3, -5))
    }

    it("should keep the index through both lenses and preserve other fields when changing types") {
      val lines = Lens({ order: Order<Int> -> order.lines }, { order, updated: List<Line<String>> -> Order(order.id, updated) })
      val price = Lens({ line: Line<Int> -> line.price }, { line, updated: String -> Line(line.name, updated) })
      val prices = lines andThen IndexedTraversal.list() andThen price
      val order = Order(42, listOf(Line("tea", -1), Line("cake", 450), Line("coffee", -2)))
      val validated = object : ValidatedApplicative<ListMonoid> { override val type = ListMonoid::class.java }

      prices.getAll(order) shouldBe listOf(0 to -1, 1 to 450, 2 to -2)
      prices.modify { index, value -> "$index:$value" }(order) shouldBe
        Order(42, listOf(Line("tea", "0:-1"), Line("cake", "1:450"), Line("coffee", "2:-2")))
      prices.traverseOf(validated, { index, value ->
        if (value >= 0) Validated.valid(value.toString()) else Validated.invalid(ListMonoid(listOf("Line ${index + 1}")))
      }, order) shouldBe Validated.invalid<ListMonoid, Order<String>>(ListMonoid(listOf("Line 1", "Line 3")))
    }
  }
})
