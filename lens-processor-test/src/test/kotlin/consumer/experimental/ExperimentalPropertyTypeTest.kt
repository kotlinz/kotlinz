package consumer.experimental

import com.github.kotlinz.kotlinz.optics.GenerateLenses
import com.github.kotlinz.kotlinz.optics.get
import com.github.kotlinz.kotlinz.optics.set
import io.kotest.core.spec.style.FunSpec

@RequiresOptIn(level = RequiresOptIn.Level.ERROR)
@Target(AnnotationTarget.CLASS)
annotation class ExperimentalToken

@ExperimentalToken
class Token(val value: String)

@OptIn(ExperimentalToken::class)
@GenerateLenses
data class TokenAccount(val id: Int, val token: Token)

@OptIn(ExperimentalToken::class)
@GenerateLenses
data class TokenList(val tokens: List<Token>)

@OptIn(ExperimentalToken::class)
class ExperimentalPropertyTypeTest : FunSpec({
  test("updating an ordinary field without opting in preserves the experimental value") {
    val original = TokenAccount(1, Token("original"))
    val updated = updateId(original)

    check(updated.id == 2)
    check(updated.token === original.token)
  }

  test("an opted-in caller can read and update an experimental field") {
    val original = TokenAccount(1, Token("original"))
    val replacement = Token("replacement")

    check(TokenAccountLenses.token.get(original) === original.token)
    check(TokenAccountLenses.token.set(replacement)(original) == TokenAccount(1, replacement))
  }

  test("an opted-in caller can read and update a list of experimental values") {
    val original = TokenList(listOf(Token("original")))
    val replacement = listOf(Token("replacement"))

    check(TokenListLenses.tokens.get(original) == original.tokens)
    check(TokenListLenses.tokens.set(replacement)(original) == TokenList(replacement))
  }
})

private fun updateId(account: TokenAccount): TokenAccount = TokenAccountLenses.id.set(2)(account)
