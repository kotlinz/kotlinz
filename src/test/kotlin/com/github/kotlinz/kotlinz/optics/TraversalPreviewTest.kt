package com.github.kotlinz.kotlinz.optics

import com.github.kotlinz.kotlinz.data.lazylist.LazyList
import com.github.kotlinz.kotlinz.data.lazylist.LazyListTraversable
import com.github.kotlinz.kotlinz.data.lazylist.lazyListOf
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.maybe.MaybeApplicative
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class TraversalPreviewTest : DescribeSpec({
  val each = Traversal.fromTraversable<LazyList.T, Int, Int>(object : LazyListTraversable {})

  describe("Traversal.preview") {
    it("should preview an infinite LazyList without forcing its tail") {
      val values = LazyList.iterate(0) { error("Unexpected evaluation of the tail") }

      each.preview(values) shouldBe Maybe.Just(0)
      each.preview(LazyList.empty()) shouldBe Maybe.None()
    }

    it("should stop at the first match through nested traversals") {
      val rows = Traversal.fromTraversable<LazyList.T, List<Int>, List<Int>>(object : LazyListTraversable {})
      val items = Traversal.list<Int, Int>()
      val select = Prism<Int, Int>({ n ->
        check(n <= 2) { "Unexpected visit after the first match" }
        if (n == 2) Maybe.Just(n) else Maybe.None()
      }, { it })
      val values = LazyList.cons(listOf(0)) {
        LazyList.cons(listOf(1, 2, 3)) { error("Unexpected evaluation after the first match") }
      }

      ((rows andThen items) andThen select).preview(values) shouldBe Maybe.Just(2)
      (rows andThen (items andThen select)).preview(values) shouldBe Maybe.Just(2)
      (each andThen select).preview(lazyListOf(0, 1)) shouldBe Maybe.None()
    }

    it("should still collect and traverse every focus after preview") {
      val values = lazyListOf(3, 1, 2)
      each.preview(values) shouldBe Maybe.Just(3)
      each.getAll(values) shouldBe listOf(3, 1, 2)

      val result = each.traverseOf(object : MaybeApplicative {}, { Maybe.Just(it * 2) }, values)
      (Maybe.narrow(result) fmap { LazyList.narrow(it).toList() }) shouldBe Maybe.Just(listOf(6, 2, 4))
    }
  }
})
