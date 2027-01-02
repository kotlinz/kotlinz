package com.github.kotlinz.kotlinz.optics

import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.law.LensLaw
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe
import java.util.Collections
import java.util.IdentityHashMap
import java.util.SortedMap
import java.util.TreeMap

class MapEntryLensTest : DescribeSpec({
  val theme = Lens.at<String, String?>("theme")
  val missing = mapOf("locale" to "en")
  val present = missing + ("theme" to "light")
  val presentNull = missing + ("theme" to null)

  describe("Lens.at") {
    it("should satisfy lens laws for missing, present and null entries") {
      LensLaw(theme).assertSatisfyingLensLaw(
        listOf(emptyMap(), missing, present, presentNull),
        listOf(Maybe.None(), Maybe.Just("dark"), Maybe.Just(null))
      )
    }

    it("should distinguish a missing key from a present null") {
      theme.get(missing) shouldBe Maybe.None<String?>()
      theme.get(present) shouldBe Maybe.Just("light")
      theme.get(presentNull) shouldBe Maybe.Just(null)
    }

    it("should insert, replace and remove only the focused entry") {
      val source = present.toMutableMap()
      theme.set(Maybe.Just("light"))(missing) shouldBe present
      theme.set(Maybe.Just(null))(source) shouldBe presentNull
      theme.set(Maybe.None())(source) shouldBe missing
      theme.set(Maybe.None())(missing) shouldBe missing
      source shouldBe present
    }

    describe("with an access-ordered LinkedHashMap") {
      fun source(value: String? = "light") = LinkedHashMap<String, String?>(16, 0.75f, true).apply {
        put("theme", value)
        put("locale", "en")
      }

      fun assertOrderPreserved(operation: (Map<String, String?>) -> Unit) {
        val direct = source()
        operation(direct)
        direct.keys.toList() shouldBe listOf("theme", "locale")

        val backing = source()
        operation(Collections.unmodifiableMap(backing))
        backing.keys.toList() shouldBe listOf("theme", "locale")
      }

      it("should read without changing the source order") {
        assertOrderPreserved { map -> theme.get(map) shouldBe Maybe.Just("light") }
      }

      it("should read a wrapped null without changing the source order") {
        val map = source(null)
        theme.get(Collections.unmodifiableMap(map)) shouldBe Maybe.Just(null)
        map.keys.toList() shouldBe listOf("theme", "locale")
      }

      it("should set without changing the source order") {
        assertOrderPreserved { map -> theme.set(Maybe.Just(null))(map) shouldBe presentNull }
      }

      it("should modify without changing the source order") {
        assertOrderPreserved { map ->
          theme.modify { it fmap { value -> value?.uppercase() } }(map) shouldBe
            mapOf("theme" to "LIGHT", "locale" to "en")
        }
      }
    }

    describe("with equal but distinct keys in an IdentityHashMap") {
      val a = String(charArrayOf('x'))
      val b = String(charArrayOf('x'))
      val entry = Lens.at<String, Int>(a)
      val source = IdentityHashMap<String, Int>().apply {
        put(a, 1)
        put(b, 2)
      }

      it("should read each wrapped entry by reference") {
        val wrapped = Collections.unmodifiableMap(source)
        entry.get(wrapped) shouldBe Maybe.Just(1)
        Lens.at<String, Int>(b).get(wrapped) shouldBe Maybe.Just(2)
      }

      it("should preserve wrapped entries when inserting an unrelated key") {
        val wrapped = Collections.unmodifiableMap(source)
        val updated = Lens.at<String, Int>("other").set(Maybe.Just(3))(wrapped)
        updated.size shouldBe 3
        updated[a] shouldBe 1
        updated[b] shouldBe 2
        updated["other"] shouldBe 3
        wrapped.size shouldBe 2
      }

      it("should preserve wrapped entries when removing an absent key") {
        val wrapped = Collections.unmodifiableMap(source)
        val other = Lens.at<String, Int>("other")
        val updated = other.set(other.get(wrapped))(wrapped)
        updated.size shouldBe 2
        updated[a] shouldBe 1
        updated[b] shouldBe 2
      }

      it("should keep an equal but absent key distinct in a wrapped singleton") {
        val wrapped = Collections.unmodifiableMap(IdentityHashMap(mapOf(a to 1)))
        val updated = Lens.at<String, Int>(b).set(Maybe.Just(2))(wrapped)
        updated.size shouldBe 2
        updated[a] shouldBe 1
        updated[b] shouldBe 2
      }

      it("should replace only the focused entry") {
        val replaced = entry.set(Maybe.Just(3))(source)
        replaced.size shouldBe 2
        replaced[a] shouldBe 3
        replaced[b] shouldBe 2
        source[a] shouldBe 1
      }

      it("should remove only the focused entry") {
        val removed = entry.set(Maybe.None())(source)
        removed.size shouldBe 1
        removed.containsKey(a) shouldBe false
        removed[b] shouldBe 2
        source[a] shouldBe 1
      }

      it("should preserve both entries when setting the value just read") {
        val updated = entry.set(entry.get(source))(source)
        updated.size shouldBe 2
        updated[a] shouldBe 1
        updated[b] shouldBe 2
      }
    }

    it("should reject a copy that cannot match the focused key") {
      val source = Collections.unmodifiableMap(sortedMapOf(String.CASE_INSENSITIVE_ORDER, "ABC" to 1))
      shouldThrow<IllegalArgumentException> {
        Lens.at<String, Int>("abc").set(Maybe.None())(source)
      }
    }

    it("should distinguish equal keys by comparator in direct and wrapped descending maps") {
      val a = String(charArrayOf('x'))
      val b = String(charArrayOf('x'))
      val source = TreeMap<String, Int>(compareBy { it === b }).apply {
        put(a, 1)
        put(b, 2)
      }.descendingMap()

      listOf(source, Collections.unmodifiableMap(source)).forEach { map ->
        Lens.at<String, Int>(a).get(map) shouldBe Maybe.Just(1)
        Lens.at<String, Int>(b).get(map) shouldBe Maybe.Just(2)
      }
    }

    it("should prefer the comparator over a single equal key in a wrapped descending map") {
      val stored = String(charArrayOf('x'))
      val query = String(charArrayOf('x'))
      val source = TreeMap<String, Int>(compareBy { it === stored }).apply {
        put(stored, 1)
        put("other", 2)
      }.descendingMap()

      Lens.at<String, Int>(query).get(Collections.unmodifiableMap(source)) shouldBe Maybe.Just(2)
    }

    it("should satisfy lens laws for comparator-equivalent keys") {
      val entry = Lens.at<String, Int>("abc")
      val source = sortedMapOf(String.CASE_INSENSITIVE_ORDER, "ABC" to 1)
      val missing = sortedMapOf<String, Int>(String.CASE_INSENSITIVE_ORDER)

      entry.get(source) shouldBe Maybe.Just(1)
      entry.get(Collections.unmodifiableMap(source)) shouldBe Maybe.Just(1)
      LensLaw(entry).assertSatisfyingLensLaw(
        listOf(source, missing),
        listOf(Maybe.None(), Maybe.Just(2))
      )
    }

    it("should replace and remove a comparator-equivalent key without changing the source") {
      val comparator = String.CASE_INSENSITIVE_ORDER
      val source = sortedMapOf(comparator, "ABC" to 1, "zzz" to 3)
      val entry = Lens.at<String, Int>("abc")

      val replaced = entry.set(Maybe.Just(2))(source)
      val removed = entry.set(Maybe.None())(source)

      replaced.toList() shouldBe listOf("ABC" to 2, "zzz" to 3)
      removed.toList() shouldBe listOf("zzz" to 3)
      (replaced as SortedMap<String, Int>).comparator() shouldBe comparator
      (removed as SortedMap<String, Int>).comparator() shouldBe comparator
      source.toList() shouldBe listOf("ABC" to 1, "zzz" to 3)
    }

    it("should compose with a data-class field lens") {
      data class Settings(val profile: String, val overrides: Map<String, String?>)

      val overrides = Lens(Settings::overrides) { settings, entries: Map<String, String?> ->
        settings.copy(overrides = entries)
      }
      val themeOverride = overrides andThen theme
      val settings = Settings("work", missing)
      val updated = themeOverride.set(Maybe.Just("light"))(settings)

      themeOverride.get(settings) shouldBe Maybe.None<String?>()
      themeOverride.get(updated) shouldBe Maybe.Just("light")
      updated shouldBe Settings("work", present)
      themeOverride.set(Maybe.None())(updated) shouldBe settings
    }
  }
})
