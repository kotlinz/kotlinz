package consumer.deprecation

import com.github.kotlinz.kotlinz.optics.GenerateLenses
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec

@Deprecated("Use Account", level = DeprecationLevel.ERROR)
@GenerateLenses
data class LegacyAccount(val id: Int)

@Deprecated("Use Account", level = DeprecationLevel.ERROR)
class LegacyModels {
  @GenerateLenses
  data class Account(val id: Int)
}

class DeprecatedModelTest : FunSpec({
  test("the processor skips error-deprecated models") {
    shouldThrow<ClassNotFoundException> { Class.forName("consumer.deprecation.LegacyAccountLenses") }
  }

  test("the processor skips models inside error-deprecated classes") {
    shouldThrow<ClassNotFoundException> { Class.forName("consumer.deprecation.LegacyModels_AccountLenses") }
  }
})
