package consumer.deprecation.warning

import com.github.kotlinz.kotlinz.optics.GenerateLenses
import com.github.kotlinz.kotlinz.optics.get
import com.github.kotlinz.kotlinz.optics.set
import io.kotest.core.spec.style.FunSpec

@GenerateLenses
data class Account(
  val id: Int,
  @get:Deprecated("Use id")
  val legacyId: Int,
)

@GenerateLenses
data class Profile(
  @property:Deprecated("Use name", level = DeprecationLevel.WARNING)
  val alias: String,
  val name: String,
)

class WarningDeprecationTest : FunSpec({
  test("lenses retain warning-deprecated getters and preserve their values") {
    val original = Account(1, 42)

    check(AccountLenses.id.set(2)(original) == Account(2, 42))
    check(AccountLenses.legacyId.get(original) == 42)
    check(AccountLenses.legacyId.set(43)(original) == Account(1, 43))
  }

  test("lenses retain warning-deprecated properties and preserve their values") {
    val original = Profile("A", "Ann")

    check(ProfileLenses.name.set("Bob")(original) == Profile("A", "Bob"))
    check(ProfileLenses.alias.get(original) == "A")
    check(ProfileLenses.alias.set("B")(original) == Profile("B", "Ann"))
  }
})
