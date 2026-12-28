package consumer.deprecation.property

import com.github.kotlinz.kotlinz.optics.GenerateLenses
import com.github.kotlinz.kotlinz.optics.get
import com.github.kotlinz.kotlinz.optics.set
import io.kotest.core.spec.style.FunSpec

@GenerateLenses
data class Account(
  @property:Deprecated("Use id", level = DeprecationLevel.HIDDEN)
  val oldId: Int,
  val id: Int,
  @property:Deprecated("Use id", level = DeprecationLevel.ERROR)
  val legacyId: Int,
)

class DeprecatedPropertyTest : FunSpec({
  test("lenses skip hidden and error-deprecated properties and preserve their values") {
    val original = Account(10, 1, 42)

    check(AccountLenses::class.java.declaredMethods.none { it.name in setOf("getOldId", "getLegacyId") })
    check(AccountLenses.id.get(original) == 1)
    check(AccountLenses.id.set(2)(original) == Account(10, 2, 42))
  }
})
