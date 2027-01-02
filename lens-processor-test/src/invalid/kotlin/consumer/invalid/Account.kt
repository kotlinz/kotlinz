package consumer.invalid

import com.github.kotlinz.kotlinz.optics.GenerateLenses

@RequiresOptIn(level = RequiresOptIn.Level.ERROR)
@Target(AnnotationTarget.CLASS)
private annotation class ExperimentalModel

@ExperimentalModel
@GenerateLenses
data class Account(val id: Int)

private object Markers {
  @RequiresOptIn(level = RequiresOptIn.Level.ERROR)
  @Target(AnnotationTarget.CLASS)
  annotation class ExperimentalOwner
}

@Markers.ExperimentalOwner
@GenerateLenses
data class Owner(val name: String)
