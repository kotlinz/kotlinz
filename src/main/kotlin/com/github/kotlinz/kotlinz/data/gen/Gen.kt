package com.github.kotlinz.kotlinz.data.gen

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.state.State
import com.github.kotlinz.kotlinz.syntax.MonadScope
import com.github.kotlinz.kotlinz.syntax.runFx

/**
 * A pure random generator: a [State] computation over a SplitMix64 [Seed].
 *
 * Running a generator with the same seed always produces the same value and next seed, so random
 * programs are reproducible and testable. Building on [State] reuses its threading of the seed,
 * while the dedicated [Seed] provides good statistical quality without any mutable `Random`.
 *
 * Instances: [GenFunctor], [GenApplicative], [GenMonad].
 *
 * ```kotlin
 * val point = Gen.fx { Pair(Gen.choose(0, 9).bind(), Gen.boolean().bind()) }
 * point.sample(42L) == point.sample(42L) // true
 * Gen.listOf(3, Gen.oneOf(Gen.pure("a"), Gen.pure("b"))).sample(1L) // [b, b, a]
 * ```
 *
 * @property state the underlying seed-threading computation.
 */
class Gen<A>(val state: State<Seed, A>): K1<Gen.T, A> {
  class T

  companion object {
    /** Downcasts a higher-kinded representation back to [Gen]. */
    fun <A> narrow(v: K1<T, A>): Gen<A> = v as Gen<A>

    // Monad
    /** A generator that always yields [v] and leaves the seed untouched. */
    fun <A> pure(v: A): Gen<A> = monad.pure(v)
    /** Flattens a generator of generators. */
    fun <A> join(v: K1<T, K1<T, A>>): Gen<A> = monad.join(v)
    private val monad = object: GenMonad {}
    /**
     * Builds a [Gen] with monad comprehension syntax.
     * Each run starts a fresh block, and bound generators throw at the bind call.
     */
    fun <A> fx(block: suspend MonadScope<T>.() -> A): Gen<A> = Gen(State { seed -> GenFxScope(seed).run(block) })

    // Primitives
    /** Uniformly distributed 64-bit values. */
    fun long(): Gen<Long> = Gen(State { seed -> seed.next() })
    /** Uniformly distributed 32-bit values. */
    fun int(): Gen<Int> = long() fmap { (it ushr 32).toInt() }
    /** `true` or `false` with equal probability. */
    fun boolean(): Gen<Boolean> = long() fmap { it < 0 }
    /** Uniformly distributed doubles in `[0, 1)`. */
    fun double(): Gen<Double> = long() fmap { (it ushr 11) * DOUBLE_UNIT }
    /**
     * Integers in the inclusive range `[min, max]` (modulo bias is below 2^-32).
     * @throws IllegalArgumentException if [min] is greater than [max].
     */
    fun choose(min: Int, max: Int): Gen<Int> {
      require(min <= max) { "Minimum ($min) must be less than or equal to maximum ($max)." }
      val size = max.toLong() - min + 1
      return long() fmap { (min + Math.floorMod(it, size)).toInt() }
    }
    /**
     * Integers in [range].
     * @throws IllegalArgumentException if [range] is empty.
     */
    fun int(range: IntRange): Gen<Int> = choose(range.first, range.last)

    // Combinators
    /**
     * Picks one of [values] by sampling its index approximately uniformly with [choose].
     * If the number of values is not a power of two, selection inherits the modulo bias of [choose].
     * @throws IllegalArgumentException if no values are supplied.
     */
    fun <A> elements(vararg values: A): Gen<A> {
      require(values.isNotEmpty()) { "At least one value is required." }
      val candidates = values.copyOf()
      return choose(0, candidates.lastIndex) fmap { candidates[it] }
    }
    /**
     * Uses [elements] to pick one of [gens] approximately uniformly, then runs it.
     * If the number of generators is not a power of two, selection inherits the modulo bias of [choose].
     * @throws IllegalArgumentException if no generators are supplied.
     */
    fun <A> oneOf(vararg gens: Gen<A>): Gen<A> {
      require(gens.isNotEmpty()) { "At least one generator is required." }
      return elements(*gens) bind { it }
    }
    /**
     * Runs [gen] [size] times, threading the seed, and collects the results.
     * A non-positive [size] yields an empty list, skips [gen], and leaves the seed unchanged.
     */
    fun <A> listOf(size: Int, gen: Gen<A>): Gen<List<A>> = Gen(State { seed -> collect(size, gen, seed) })
    /**
     * Runs [size] first, then collects that many results from [gen] using the seed returned by [size].
     * If [size] yields a non-positive value, the result is an empty list. Collection skips [gen]
     * and consumes no further seed steps.
     */
    fun <A> listOf(size: Gen<Int>, gen: Gen<A>): Gen<List<A>> = size bind { listOf(it, gen) }

    private const val DOUBLE_UNIT = 1.0 / (1L shl 53)

    private fun <A> collect(size: Int, gen: Gen<A>, seed: Seed): Pair<List<A>, Seed> {
      if (size <= 0) return Pair(emptyList(), seed)

      var currentSeed = seed
      val values = buildList(size) {
        repeat(size) {
          val (value, nextSeed) = gen.run(currentSeed)
          add(value)
          currentSeed = nextSeed
        }
      }
      return Pair(values, currentSeed)
    }
  }

  // Monad
  /** Maps the generated value. */
  infix fun <B> fmap(f: (A) -> B): Gen<B> = monad.fmap(f, this)
  /** Runs [f], then this generator, and applies the function to the value. */
  infix fun <B> ap(f: Gen<(A) -> B>): Gen<B> = monad.ap(f, this)
  /** Runs this generator, then the generator chosen by [f] with the advanced seed. */
  infix fun <B> bind(f: (A) -> Gen<B>): Gen<B> = monad.bind(f, this)
  private val monad = object: GenMonad {}

  /** Generates a value from [seed], returning it with the advanced seed. */
  fun run(seed: Seed): Pair<A, Seed> = state.run(seed)
  /** Generates a value from the raw seed [seed]. */
  fun sample(seed: Long): A = run(Seed(seed)).first
}

private class GenFxScope(private var seed: Seed) : MonadScope<Gen.T> {
  fun <A> run(block: suspend MonadScope<Gen.T>.() -> A): Pair<A, Seed> = Pair(runFx(block), seed)

  override suspend fun <A> K1<Gen.T, A>.bind(): A {
    val (value, nextSeed) = Gen.narrow(this).run(seed)
    seed = nextSeed
    return value
  }
}
