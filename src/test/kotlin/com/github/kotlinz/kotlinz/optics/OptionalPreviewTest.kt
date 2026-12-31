package com.github.kotlinz.kotlinz.optics

import com.github.kotlinz.kotlinz.data.maybe.Maybe
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class OptionalPreviewTest : DescribeSpec({
  describe("getMaybe and preview") {
    it("should agree through all three views of a composed prism") {
      val prism = Prism.just<Maybe<Int?>, Maybe<String>>() andThen Prism.just<Int?, String>()
      val optional: Optional<Maybe<Maybe<Int?>>, Maybe<Maybe<String>>, Int?, String> = prism
      val fold: Fold<Maybe<Maybe<Int?>>, Int?> = prism

      fun checkFocus(source: Maybe<Maybe<Int?>>, expected: Maybe<Int?>) {
        prism.getMaybe(source) shouldBe expected
        optional.getMaybe(source) shouldBe expected
        fold.preview(source) shouldBe expected
      }

      checkFocus(Maybe.Just(Maybe.Just(1)), Maybe.Just(1))
      checkFocus(Maybe.Just(Maybe.Just(null)), Maybe.Just(null))
      checkFocus(Maybe.Just(Maybe.None()), Maybe.None())
      checkFocus(Maybe.None(), Maybe.None())
    }

    it("should use specialized preview dispatch through both getMaybe helpers") {
      val fallback = Prism<Int, Int>({ error("Unexpected matcher call") }, { it })
      val prism = object : Prism<Int, Int, Int, Int> by fallback, PreviewableFold<Int, Int> {
        override fun <B> firstMappedFocus(s: Int, f: (Int) -> Maybe<B>): Maybe<B> = f(s)
      }
      val optional: Optional<Int, Int, Int, Int> = prism

      prism.getMaybe(1) shouldBe Maybe.Just(1)
      optional.getMaybe(1) shouldBe Maybe.Just(1)
    }

    it("should match once per read without rebuilding the source") {
      var matches = 0
      val match = { source: Maybe<Int?> ->
        matches++
        source
      }
      val prism = Prism<Maybe<Int?>, Int?>(match, { error("Unexpected reverse constructor call") })
      val optional = Optional<Maybe<Int?>, Int?>(match, { _, _ -> error("Unexpected setter call") })

      listOf<Maybe<Int?>>(Maybe.Just(1), Maybe.Just(null), Maybe.None()).forEach { source ->
        matches = 0
        prism.getMaybe(source) shouldBe source
        matches shouldBe 1
        optional.getMaybe(source) shouldBe source
        matches shouldBe 2
      }
    }
  }
})
