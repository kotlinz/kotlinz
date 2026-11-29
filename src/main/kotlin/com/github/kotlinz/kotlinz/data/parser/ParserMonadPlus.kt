package com.github.kotlinz.kotlinz.data.parser

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.monad.MonadPlus

/**
 * [MonadPlus] instance for [Parser].
 *
 * For the right-zero law, binding a parser to [mzero] and running [mzero] directly both
 * return [ParseResult.Failure] for the same input and starting offset. This equivalence
 * ignores the failure offset and expected items. If the first parser succeeds, [mzero]
 * runs at its ending offset, whereas standalone [mzero] reports the starting offset.
 */
interface ParserMonadPlus: MonadPlus<Parser.T>, ParserMonad, ParserAlternative {
  override fun <A> mzero(): Parser<A> = empty()
  override fun <A> mplus(m1: K1<Parser.T, A>, m2: K1<Parser.T, A>): Parser<A> = orElse(m1, m2)
}
