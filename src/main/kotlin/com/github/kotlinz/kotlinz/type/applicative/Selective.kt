package com.github.kotlinz.kotlinz.type.applicative

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.data.const.ConstSelective
import com.github.kotlinz.kotlinz.data.either.Either
import com.github.kotlinz.kotlinz.type.monad.MonadSelective

/**
 * A selective applicative functor: an [Applicative] where the result of one effect determines
 * whether the result of a second, statically known effect is needed. It sits between Applicative
 * (all effects are static) and Monad (effects may be arbitrary functions of earlier results).
 *
 * Whether unchosen effects are skipped depends on the instance. [MonadSelective] skips them,
 * while [ConstSelective] statically collects every possible effect, including both branches
 * of [ifS].
 *
 * Laws (with `either(f, g)` eliminating an [Either]):
 * - Identity: `select(x, pure(id)) == fmap(either(id, id), x)`
 * - Distributivity: `select(pure(x), y *> z) == select(pure(x), y) *> select(pure(x), z)`
 * - Associativity: `select(x, select(y, z)) == select(select(fmap(f, x), fmap(g, y)), fmap(h, z))`
 *   where `f = { it.fmap(Right) }`, `g = { y -> { a -> y.bimap({ Pair(it, a) }, { it(a) }) } }`
 *   and `h = { z -> { (x, y) -> z(x)(y) } }`
 *
 * @see Applicative
 * @see MonadSelective
 * @see ConstSelective
 */
interface Selective<T>: Applicative<T> {
  /**
   * Uses the value from `fab` on `Right`, or applies the function from `fn` to the value on `Left`.
   * Whether the effect of `fn` is skipped on `Right` depends on the instance.
   */
  fun <A, B> select(fab: K1<T, Either<A, B>>, fn: K1<T, (A) -> B>): K1<T, B>

  /**
   * Applies the function from `fl` to the value in `Left` or from `fr` to the value in `Right`.
   * Whether the unchosen branch effect is skipped depends on the instance.
   */
  fun <A, B, C> branch(fab: K1<T, Either<A, B>>, fl: K1<T, (A) -> C>, fr: K1<T, (B) -> C>): K1<T, C> =
    select(select(fmap(::nestRight, fab), fmap({ f -> { a: A -> Either.Right<B, C>(f(a)) } }, fl)), fr)

  /**
   * Uses the result of `t` when `cond` yields `true` and the result of `e` when it yields `false`.
   * Whether the unchosen branch effect is skipped depends on the instance.
   */
  fun <A> ifS(cond: K1<T, Boolean>, t: K1<T, A>, e: K1<T, A>): K1<T, A> =
    branch(fmap(::toEither, cond), fmap({ a -> { _: Unit -> a } }, t), fmap({ a -> { _: Unit -> a } }, e))

  /**
   * Uses the result of `act` when `cond` yields `true` and `pure(Unit)` when it yields `false`.
   * Whether the effect of `act` is skipped on `false` depends on the instance.
   */
  fun whenS(cond: K1<T, Boolean>, act: K1<T, Unit>): K1<T, Unit> = ifS(cond, act, pure(Unit))
}

private fun <A, B, C> nestRight(e: Either<A, B>): Either<A, Either<B, C>> = when (e) {
  is Either.Left -> Either.Left(e.value)
  is Either.Right -> Either.Right(Either.Left(e.value))
}

private fun toEither(b: Boolean): Either<Unit, Unit> = if (b) Either.Left(Unit) else Either.Right(Unit)
