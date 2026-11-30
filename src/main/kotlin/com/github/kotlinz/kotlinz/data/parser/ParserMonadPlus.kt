package com.github.kotlinz.kotlinz.data.parser

import com.github.kotlinz.kotlinz.K1
import com.github.kotlinz.kotlinz.type.monad.MonadPlus

/**
 * MonadPlus instance for [Parser].
 *
 * For right zero, both parsers fail for the same input and starting offset. This equivalence
 * ignores [ParseError] diagnostics, including the failure offset and expected items. After a
 * consuming success, [bind] runs [mzero] at the ending offset, while standalone [mzero] fails
 * at the starting offset.
 */
interface ParserMonadPlus: MonadPlus<Parser.T>, ParserMonad, ParserAlternative {
  override fun <A> mzero(): Parser<A> = empty()
  override fun <A> mplus(m1: K1<Parser.T, A>, m2: K1<Parser.T, A>): Parser<A> = orElse(m1, m2)
}
