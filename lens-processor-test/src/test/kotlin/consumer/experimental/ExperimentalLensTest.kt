package consumer.experimental

import com.github.kotlinz.kotlinz.optics.GenerateLenses
import com.github.kotlinz.kotlinz.optics.get
import com.github.kotlinz.kotlinz.optics.set
import io.kotest.core.spec.style.FunSpec

@RequiresOptIn(level = RequiresOptIn.Level.ERROR)
@Target(AnnotationTarget.CLASS)
annotation class ExperimentalModel

@RequiresOptIn(level = RequiresOptIn.Level.ERROR)
@Target(AnnotationTarget.CLASS)
internal annotation class InternalModel

@ExperimentalModel
@InternalModel
@GenerateLenses
data class Account(val id: Int)

@OptIn(ExperimentalModel::class, InternalModel::class)
class ExperimentalLensTest : FunSpec({
  test("generated lenses retain the model's opt-in markers") {
    val markers = AccountLenses::class.java.annotations.map { it.annotationClass.simpleName }
    check("ExperimentalModel" in markers)
    check("InternalModel" in markers)
  }

  test("an opted-in caller can read and update the model") {
    val original = Account(1)

    check(AccountLenses.id.get(original) == 1)
    check(AccountLenses.id.set(2)(original) == Account(2))
  }
})
