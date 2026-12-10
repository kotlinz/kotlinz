package com.github.kotlinz.kotlinz.optics

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.lazylist.LazyList
import com.github.kotlinz.kotlinz.data.lazylist.LazyListFoldable
import com.github.kotlinz.kotlinz.data.lazylist.lazyListOf
import com.github.kotlinz.kotlinz.data.listk.ListK
import com.github.kotlinz.kotlinz.data.listk.ListKFoldable
import com.github.kotlinz.kotlinz.data.listk.listKOf
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class GetterFoldTest : DescribeSpec({
  val sum = MonoidOf(0) { a: Int, b: Int -> a + b }
  val length = Getter { s: String -> s.length }
  val digits = Fold { s: String -> s.filter(Char::isDigit).toList() }

  describe("Getter") {
    it("should view the focus") { length.view("abc") shouldBe 3 }

    it("should compose with getters, lenses and isos") {
      (length andThen Getter { n: Int -> n * 2 }).view("ab") shouldBe 4
      (Lens.first<String, String, Int>() andThen length).view("abc" to 1) shouldBe 3
      (Iso({ n: Int -> n.toString() }, { s: String -> s.toInt() }) andThen length).view(1234) shouldBe 4
    }

    it("should treat lenses and isos as getters") {
      Lens.second<Int, Int, String>().view("a" to 7) shouldBe 7
      Iso({ n: Int -> -n }, { n: Int -> -n }).view(3) shouldBe -3
    }

    it("should behave as a single-focus fold") {
      length.toListOf("ab") shouldBe listOf(2)
      length.preview("") shouldBe Maybe.Just(0)
    }
  }

  describe("Fold") {
    val lazyFold = Fold.fromFoldable<LazyList.T, Int>(object : LazyListFoldable {})
    val listFold = Fold.fromFoldable<ListK.T, Int>(object : ListKFoldable {})

    it("should fold, list and preview the foci") {
      digits.toListOf("a1b2") shouldBe listOf('1', '2')
      digits.preview("abc") shouldBe Maybe.None()
      digits.preview("x9y8") shouldBe Maybe.Just('9')
      digits.foldMapOf(sum, { it.digitToInt() }, "a1b2c3") shouldBe 6
    }

    it("should reduce plain values directly and through a fold with the same dictionary") {
      val input = listKOf(1, 2, 3)
      val double = { value: Int -> value * 2 }

      input.foldMap(sum, double) shouldBe 12
      listFold.foldMapOf(sum, double, input) shouldBe 12
    }

    it("should return the dictionary identity for empty input") {
      val input = ListK.empty<Int>()
      val failOnElement: (Int) -> Int = { error("Unexpected element in an empty list") }

      input.foldMap(sum, failOnElement) shouldBe sum.empty
      listFold.foldMapOf(sum, failOnElement, input) shouldBe sum.empty
    }

    it("should combine mapped values from left to right with a noncommutative dictionary") {
      val input = listKOf(3, 1, 2)
      val concatenate = MonoidOf("") { a, b -> a + b }
      val bracket = { value: Int -> "[$value]" }

      input.foldMap(concatenate, bracket) shouldBe "[3][1][2]"
      listFold.foldMapOf(concatenate, bracket, input) shouldBe "[3][1][2]"
    }

    it("should preview an infinite LazyList without forcing its tail") {
      val values = LazyList.iterate(0) { error("Unexpected evaluation of the tail") }

      lazyFold.preview(values) shouldBe Maybe.Just(0)
      lazyFold.preview(LazyList.empty()) shouldBe Maybe.None()
    }

    it("should visit every LazyList focus in order for full folds") {
      val visited = mutableListOf<Int>()
      fun values() = lazyListOf(3, 1, 2) fmap { it.also(visited::add) }

      val input = values()
      lazyFold.preview(input) shouldBe Maybe.Just(3)
      visited shouldBe listOf(3)
      lazyFold.toListOf(input) shouldBe listOf(3, 1, 2)
      visited shouldBe listOf(3, 1, 2)

      visited.clear()
      val concatenate = MonoidOf("") { a, b -> a + b }
      lazyFold.foldMapOf(concatenate, { "[$it]" }, values()) shouldBe "[3][1][2]"
      visited shouldBe listOf(3, 1, 2)
    }

    it("should preview the first matching focus of composed folds over an infinite LazyList") {
      val expand = Fold { n: Int -> listOf(n, n + 1) }
      val select = Fold { n: Int -> listOf(n).filter { it >= 3 } }
      val input = LazyList.iterate(0) {
        check(it < 2) { "Unexpected evaluation after the first match" }
        it + 1
      }

      ((lazyFold andThen expand) andThen select).preview(input) shouldBe Maybe.Just(3)
      (lazyFold andThen (expand andThen select)).preview(input) shouldBe Maybe.Just(3)
    }

    it("should stop composed preview before later lazy cells and collect all foci in order") {
      val visited = mutableListOf<Int>()
      val input = lazyListOf(0, 2, 1, 3) fmap { it.also(visited::add) }
      val composed = lazyFold andThen Fold { n: Int -> if (n < 2) emptyList() else listOf(n, -n) }

      composed.preview(input) shouldBe Maybe.Just(2)
      visited shouldBe listOf(0, 2)
      composed.toListOf(input) shouldBe listOf(2, -2, 3, -3)
      visited shouldBe listOf(0, 2, 1, 3)
      composed.preview(lazyListOf(0, 1)) shouldBe Maybe.None()
    }

    it("should fold in order without calling Foldable.toList") {
      val foldable = object : ListKFoldable {
        override fun <A> toList(v: K1<ListK.T, A>): List<A> = error("Unexpected call to Foldable.toList")
      }
      val fold = Fold.fromFoldable<ListK.T, Int>(foldable)
      val concatenate = MonoidOf("") { a, b -> a + b }

      fold.foldMapOf(concatenate, { "[$it]" }, listKOf(3, 1, 2)) shouldBe "[3][1][2]"
      fold.foldMapOf(concatenate, { "[$it]" }, listKOf()) shouldBe ""
    }

    it("should compose with traversals, prisms and getters") {
      (Traversal.list<String, String>() andThen digits).toListOf(listOf("a1", "2b")) shouldBe listOf('1', '2')
      (digits andThen Getter { c: Char -> c.digitToInt() }).foldMapOf(sum, { it * 10 }, "1a2") shouldBe 30
      (Prism.just<String, String>() andThen length).preview(Maybe.Just("abc")) shouldBe Maybe.Just(3)
      (Prism.just<String, String>() andThen length).preview(Maybe.None()) shouldBe Maybe.None()
    }

    it("should treat traversals and optionals as folds") {
      Traversal.list<Int, Int>().foldMapOf(sum, { it }, listOf(1, 2, 3)) shouldBe 6
      Prism.just<Int, Int>().preview(Maybe.Just(1)) shouldBe Maybe.Just(1)
      Traversal.maybe<Int, Int>().toListOf(Maybe.None()) shouldBe listOf()
    }
  }
})
