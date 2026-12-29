package consumer.experimental.property

import com.github.kotlinz.kotlinz.optics.GenerateLenses
import com.github.kotlinz.kotlinz.optics.get
import com.github.kotlinz.kotlinz.optics.set
import io.kotest.core.spec.style.FunSpec

@RequiresOptIn(level = RequiresOptIn.Level.ERROR)
@Target(AnnotationTarget.PROPERTY)
annotation class ExperimentalField

@GenerateLenses
data class Account(
  val id: Int,
  @ExperimentalField val token: String,
)

class ExperimentalPropertyTest : FunSpec({
  val original = Account(1, "secret")

  test("updating an ordinary lens preserves the experimental field without opt-in") {
    check(AccountLenses.id.set(2)(original) == Account(2, "secret"))
  }

  test("the experimental lens retains the property marker") {
    val annotations = AccountLenses::class.java.getDeclaredMethod("getToken\$annotations").annotations
    check(annotations.any { it.annotationClass.simpleName == "ExperimentalField" })
  }

  test("an opted-in caller can read and update the experimental field") {
    @OptIn(ExperimentalField::class)
    run {
      check(AccountLenses.token.get(original) == "secret")
      check(AccountLenses.token.set("new")(original) == Account(1, "new"))
    }
  }
})
