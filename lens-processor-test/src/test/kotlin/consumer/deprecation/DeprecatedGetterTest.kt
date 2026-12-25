package consumer.deprecation

import com.github.kotlinz.kotlinz.optics.GenerateLenses
import com.github.kotlinz.kotlinz.optics.get
import com.github.kotlinz.kotlinz.optics.set
import io.kotest.core.spec.style.FunSpec

@GenerateLenses
data class Account(
  val id: Int,
  @get:Deprecated("Use id", level = DeprecationLevel.ERROR)
  val legacyId: Int,
)

@GenerateLenses
data class Profile(
  @get:Deprecated("Use name", level = DeprecationLevel.HIDDEN)
  val alias: String,
  val name: String,
)

class DeprecatedGetterTest : FunSpec({
  test("lenses skip error-deprecated getters and preserve their values") {
    val original = Account(1, 42)

    check(AccountLenses::class.java.declaredMethods.none { it.name == "getLegacyId" })
    check(AccountLenses.id.get(original) == 1)
    check(AccountLenses.id.set(2)(original) == Account(2, 42))
  }

  test("lenses skip hidden getters before the updated property") {
    val original = Profile("A", "Ann")

    check(ProfileLenses::class.java.declaredMethods.none { it.name == "getAlias" })
    check(ProfileLenses.name.get(original) == "Ann")
    check(ProfileLenses.name.set("Bob")(original) == Profile("A", "Bob"))
  }
})
