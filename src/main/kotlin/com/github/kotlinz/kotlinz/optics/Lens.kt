package com.github.kotlinz.kotlinz.optics

import com.github.kotlinz.kotlinz.K3
import com.github.kotlinz.kotlinz.data.forget.Forget
import com.github.kotlinz.kotlinz.data.forget.ForgetStrong
import com.github.kotlinz.kotlinz.data.maybe.Maybe
import com.github.kotlinz.kotlinz.data.monoidof.MonoidOf
import com.github.kotlinz.kotlinz.type.profunctor.Choice
import com.github.kotlinz.kotlinz.type.profunctor.Strong
import java.util.IdentityHashMap
import java.util.SortedMap
import java.util.Spliterator
import java.util.TreeMap

/**
 * A focus on exactly one `A` inside an `S` (polymorphic: replacing it with a `B` yields a `T`).
 *
 * Profunctor encoding: a `Lens` lifts any [Strong] profunctor value `P<A, B>` to `P<S, T>` via the
 * generic method [runStrong]. Use the [Lens] factory and the [get] / [set] / [modify] helpers.
 * Every `Lens` is an [Optional] and a [Getter].
 *
 * Laws:
 * - Get-set: `get(set(b)(s)) == b`
 * - Set-get: `set(get(s))(s) == s`
 * - Set-set: `set(b2)(set(b1)(s)) == set(b2)(s)`
 *
 * ```kotlin
 * data class Person(val name: String, val age: Int)
 * val age = Lens({ p: Person -> p.age }, { p: Person, a: Int -> p.copy(age = a) })
 * age.get(Person("Ann", 30))                 // 30
 * age.set(31)(Person("Ann", 30))             // Person(Ann, 31)
 * age.modify { it + 1 }(Person("Ann", 30))   // Person(Ann, 31)
 * ```
 */
interface Lens<S, T, A, B> : Optional<S, T, A, B>, Getter<S, A> {
  /** Lifts [pab] through this lens using [strong]. */
  fun <P, F> runStrong(strong: Strong<P, F>, pab: K3<P, F, A, B>): K3<P, F, S, T>

  override fun <R> runGetter(pab: Forget<R, A, A>): Forget<R, S, S> =
    Forget.narrow(runStrong(object : ForgetStrong<R> {}, pab.retag<B>())).retag()

  override fun <R> runFold(monoid: MonoidOf<R>, pab: Forget<R, A, A>): Forget<R, S, S> = runGetter(pab)

  override fun <P, F, Q> runOptional(profunctor: Q, pab: K3<P, F, A, B>): K3<P, F, S, T> where Q : Strong<P, F>, Q : Choice<P, F> =
    runStrong(profunctor, pab)

  /** Hosts ready-made lenses such as [first], [second], and [at]. */
  companion object
}

/** Builds a [Lens] from a getter and a setter. */
fun <S, T, A, B> Lens(get: (S) -> A, set: (S, B) -> T): Lens<S, T, A, B> = object : Lens<S, T, A, B> {
  override fun <P, F> runStrong(strong: Strong<P, F>, pab: K3<P, F, A, B>): K3<P, F, S, T> =
    strong.dimap({ s: S -> Pair(get(s), s) }, { (b, s): Pair<B, S> -> set(s, b) }, strong.first<A, B, S>(pab))
}

/** The lens on the first component of a pair. */
fun <A, B, C> Lens.Companion.first(): Lens<Pair<A, C>, Pair<B, C>, A, B> = object : Lens<Pair<A, C>, Pair<B, C>, A, B> {
  override fun <P, F> runStrong(strong: Strong<P, F>, pab: K3<P, F, A, B>) = strong.first<A, B, C>(pab)
}

/** The lens on the second component of a pair. */
fun <A, B, C> Lens.Companion.second(): Lens<Pair<C, A>, Pair<C, B>, A, B> = object : Lens<Pair<C, A>, Pair<C, B>, A, B> {
  override fun <P, F> runStrong(strong: Strong<P, F>, pab: K3<P, F, A, B>) = strong.second<A, B, C>(pab)
}

/**
 * Focuses on the entry at [key]. A missing key is [Maybe.None], while a present key is [Maybe.Just],
 * even when its value is null. Setting [Maybe.Just] inserts or replaces the entry, and setting
 * [Maybe.None] removes it. Updates preserve the comparator of a [SortedMap] and the reference
 * equality of keys in an [IdentityHashMap]. For other maps, updates retry with reference equality
 * if a regular copy merges entries or changes whether [key] is present. If neither copy preserves
 * both, the update throws [IllegalArgumentException]. Reads preserve the access order
 * of a [LinkedHashMap] even through standard map wrappers.
 */
fun <K, V> Lens.Companion.at(key: K): Lens<Map<K, V>, Map<K, V>, Maybe<V>, Maybe<V>> =
  Lens(
    get = { map -> map.readEntry(key) },
    set = { map, entry ->
      val copy = when (map) {
        is SortedMap<K, V> -> TreeMap(map)
        is IdentityHashMap<K, V> -> IdentityHashMap(map)
        else -> map.copyForUpdate(key)
      }
      when (entry) {
        is Maybe.Just -> copy[key] = entry.value
        is Maybe.None -> copy.remove(key)
      }
      copy
    }
  )

private fun <K, V> Map<K, V>.readEntry(key: K): Maybe<V> {
  if (!containsKey(key)) return Maybe.None()

  if (this is SortedMap<K, V>) return Maybe.Just(getValue(key))

  // Unlike LinkedHashMap, a descending TreeMap has ORDERED keys without SUBSIZED, even through wrappers.
  val keySpliterator = keys.spliterator()
  val linkedOrder = keySpliterator.hasCharacteristics(Spliterator.ORDERED or Spliterator.SUBSIZED)
  if (linkedOrder && !keySpliterator.hasCharacteristics(Spliterator.SORTED)) {
    entries.singleOrNull { key == it.key }?.let { return Maybe.Just(it.value) }
  }
  return Maybe.Just(getValue(key))
}

private fun <K, V> Map<K, V>.copyForUpdate(key: K): MutableMap<K, V> {
  val present = containsKey(key)
  val copy = toMutableMap()
  if (copy.size == size && copy.containsKey(key) == present) return copy

  val identityCopy = IdentityHashMap(this)
  require(identityCopy.size == size && identityCopy.containsKey(key) == present) {
    "Cannot copy map without losing entries or changing key lookup"
  }
  return identityCopy
}

/** Reads the focus. */
fun <S, T, A, B> Lens<S, T, A, B>.get(s: S): A =
  Forget.narrow(runStrong(object : ForgetStrong<A> {}, Forget<A, A, B> { it })).run(s)

/** Replaces the focus with [b]. */
fun <S, T, A, B> Lens<S, T, A, B>.set(b: B): (S) -> T = modify { b }

/** Modifies the focus with [f]. */
fun <S, T, A, B> Lens<S, T, A, B>.modify(f: (A) -> B): (S) -> T = over(f)

/** Composes with [other], focusing first through this lens and then through [other]. */
infix fun <S, T, A, B, C, D> Lens<S, T, A, B>.andThen(other: Lens<A, B, C, D>): Lens<S, T, C, D> = object : Lens<S, T, C, D> {
  override fun <P, F> runStrong(strong: Strong<P, F>, pab: K3<P, F, C, D>): K3<P, F, S, T> =
    this@andThen.runStrong(strong, other.runStrong(strong, pab))
}
