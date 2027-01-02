package com.github.kotlinz.kotlinz.data.monoidof

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.group.Monoid

/**
 * A first-class monoid dictionary for values of type A.
 *
 * Use it when a monoid has to be passed around as a value, e.g. for plain types such as `Int`
 * that cannot implement [Monoid] themselves, or to derive a new monoid via an isomorphism.
 * Has an instance for Invariant.
 *
 * ```kotlin
 * val sum = MonoidOf(0) { a: Int, b: Int -> a + b }
 * val strings = MonoidOf.from(StringMonoid::class.java).imap({ it.value }, { it.toStringMonoid() })
 * strings.combine("foo", "bar") // "foobar"
 * ```
 */
class MonoidOf<A> private constructor(
  val combine: (A, A) -> A,
  private val identity: () -> A,
  internal val sourceClass: Class<A>? = null,
  internal val reductionClass: Class<A>? = sourceClass
): K1<MonoidOf.T, A> {
  constructor(empty: A, combine: (A, A) -> A) : this(combine, { empty })

  val empty: A get() = identity()
  /** Higher-kinded witness tag for [MonoidOf]. */
  class T

  companion object {
    /** Downcasts a higher-kinded value back to [MonoidOf]. */
    fun <A> narrow(v: K1<T, A>): MonoidOf<A> = v as MonoidOf<A>
    /** Builds a dictionary from a [Monoid] implementation class. */
    fun <A: Monoid<*, A>> from(type: Class<A>): MonoidOf<A> = forReduction(type)

    internal fun <A: Monoid<*, A>> forReduction(type: Class<A>): MonoidOf<A> {
      val monoid = type.getConstructor().newInstance()
      val empty = monoid.mzero()
      return MonoidOf(monoid::op, { empty }, reductionClass = type)
    }

    internal fun <A: Monoid<*, A>> fromClass(type: Class<A>): MonoidOf<A> =
      MonoidOf({ a, b -> Monoid.op(type, a, b) }, { Monoid.mzero(type) }, type)

    // The legacy JVM constructors erased the self-bound on the value type.
    @Suppress("UNCHECKED_CAST")
    internal fun <A> fromLegacyClass(type: Class<A>, role: String = "log"): MonoidOf<A> {
      require(Monoid::class.java.isAssignableFrom(type)) {
        "${role.replaceFirstChar { it.uppercase() }} class ${type.name} must implement Monoid. Supply a MonoidOf dictionary for plain $role types."
      }
      return fromClass(type as Class<LegacyMonoid>) as MonoidOf<A>
    }
  }

  // Invariant
  /** Transports this monoid along the isomorphism [f] / [g]. */
  fun <B> imap(f: (A) -> B, g: (B) -> A): MonoidOf<B> = invariant.imap(f, g, this)
  private val invariant = object: MonoidOfInvariant {}
}

private interface LegacyMonoid : Monoid<Any?, LegacyMonoid>
