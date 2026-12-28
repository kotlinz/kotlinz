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

  describe("Traversal.list preview") {
    it("should read only the head and distinguish null from an empty list") {
      val items = Traversal.list<Int?, Int?>()
      val values = CountingList(listOf(null, 1, 2))

      items.preview(values) shouldBe Maybe.Just(null)
      values.reads shouldBe 1
      items.preview(emptyList()) shouldBe Maybe.None()
    }

    it("should read only through the first match in a composed preview") {
      val items = Traversal.list<Maybe<Int?>, Maybe<Int?>>() andThen Traversal.maybe<Int?, Int?>()
      val values = CountingList<Maybe<Int?>>(listOf(Maybe.None(), Maybe.Just(null), Maybe.Just(3)))
      val unmatched = CountingList<Maybe<Int?>>(listOf(Maybe.None(), Maybe.None()))

      items.preview(values) shouldBe Maybe.Just(null)
      values.reads shouldBe 2
      items.preview(unmatched) shouldBe Maybe.None()
      unmatched.reads shouldBe unmatched.size
    }

    it("should still snapshot the entire list before traversal and modification callbacks") {
      val items = Traversal.list<Int, Int>()
      val values = mutableListOf(1, 2, 3)
      items.preview(values) shouldBe Maybe.Just(1)
      items.getAll(values) shouldBe listOf(1, 2, 3)

      val result = items.traverseOf(object : MaybeApplicative {}, {
        values.clear()
        Maybe.Just(it * 2)
      }, values)
      result shouldBe Maybe.Just(listOf(2, 4, 6))

      values.addAll(listOf(1, 2, 3))
      items.modify {
        values.clear()
        it * 2
      }(values) shouldBe listOf(2, 4, 6)
    }
  }

  describe("Traversal.preview") {
    it("should preview an infinite LazyList without forcing its tail") {
      val values = LazyList.iterate(0) { error("Unexpected evaluation of the tail") }

      each.preview(values) shouldBe Maybe.Just(0)
      each.preview(LazyList.empty()) shouldBe Maybe.None()
    }

    val rows = Traversal.fromTraversable<LazyList.T, List<Int>, List<Int>>(object : LazyListTraversable {})
    val items = Traversal.list<Int, Int>()
    val itemFold: Fold<List<Int>, Int> = items
    val traversal = rows andThen items
    val fold = rows andThen itemFold

    it("should skip empty rows and stop at the first focus through both types") {
      val values = LazyList.cons(emptyList<Int>()) {
        LazyList.cons(listOf(1, 2)) { error("Unexpected evaluation after the first focus") }
      }

      traversal.preview(values) shouldBe Maybe.Just(1)
      fold.preview(values) shouldBe Maybe.Just(1)
    }

    it("should skip unmatched rows and stop at the first match through both types") {
      val select = Prism<Int, Int>({ n ->
        check(n <= 2) { "Unexpected visit after the first match" }
        if (n == 2) Maybe.Just(n) else Maybe.None()
      }, { it })
      val values = LazyList.cons(listOf(0)) {
        LazyList.cons(listOf(1, 2, 3)) { error("Unexpected evaluation after the first match") }
      }

      (traversal andThen select).preview(values) shouldBe Maybe.Just(2)
      (fold andThen select).preview(values) shouldBe Maybe.Just(2)
      (rows andThen (items andThen select)).preview(values) shouldBe Maybe.Just(2)
      (each andThen select).preview(lazyListOf(0, 1)) shouldBe Maybe.None()
    }

    it("should collect all composed foci and preserve row boundaries during traversal") {
      val values = lazyListOf(listOf(3, 1), emptyList(), listOf(2))
      fold.toListOf(values) shouldBe listOf(3, 1, 2)
      traversal.getAll(values) shouldBe listOf(3, 1, 2)

      val result = traversal.traverseOf(object : MaybeApplicative {}, { Maybe.Just(it * 2) }, values)
      (Maybe.narrow(result) fmap { LazyList.narrow(it).toList() }) shouldBe Maybe.Just(listOf(listOf(6, 2), emptyList(), listOf(4)))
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

private class CountingList<A>(private val values: List<A>) : AbstractList<A>() {
  override val size = values.size
  var reads = 0
    private set

  override fun get(index: Int): A {
    reads++
    return values[index]
  }
}
