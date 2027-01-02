package consumer.experimental

import com.github.kotlinz.kotlinz.optics.GenerateLenses
import com.github.kotlinz.kotlinz.optics.get
import com.github.kotlinz.kotlinz.optics.set
import io.kotest.core.spec.style.FunSpec

@RequiresOptIn(level = RequiresOptIn.Level.ERROR)
@Target(AnnotationTarget.CLASS)
annotation class ExperimentalModel

@ExperimentalModel
@GenerateLenses
data class Account(val id: Int)

@OptIn(ExperimentalModel::class)
class ExperimentalLensTest : FunSpec({
  test("generated lenses retain the model's opt-in marker") {
    check(AccountLenses::class.java.annotations.any { it.annotationClass.simpleName == "ExperimentalModel" })
  }

  test("an opted-in caller can read and update the model") {
    val original = Account(1)

    check(AccountLenses.id.get(original) == 1)
    check(AccountLenses.id.set(2)(original) == Account(2))
  }
})

@RequiresOptIn(level = RequiresOptIn.Level.ERROR)
@Target(AnnotationTarget.CLASS)
annotation class ExperimentalSettings

@ExperimentalSettings
class Settings {
  @GenerateLenses
  data class Override(val enabled: Boolean)

  @ExperimentalSettings
  @GenerateLenses
  data class Default(val enabled: Boolean)
}

@OptIn(ExperimentalSettings::class)
class NestedExperimentalLensTest : FunSpec({
  test("an opted-in caller can read and update a nested model") {
    val original = Settings.Override(false)

    check(!Settings_OverrideLenses.enabled.get(original))
    check(Settings_OverrideLenses.enabled.set(true)(original) == Settings.Override(true))
  }

  test("nested lenses carry the enclosing marker once even when the model repeats it") {
    listOf(Settings_OverrideLenses::class, Settings_DefaultLenses::class).forEach { lenses ->
      check(lenses.java.annotations.count { it.annotationClass.simpleName == "ExperimentalSettings" } == 1)
    }
  }
})
