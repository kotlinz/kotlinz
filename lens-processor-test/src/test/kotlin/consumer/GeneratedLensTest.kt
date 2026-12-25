package consumer

import com.github.kotlinz.kotlinz.optics.GenerateLenses
import com.github.kotlinz.kotlinz.optics.Lens
import com.github.kotlinz.kotlinz.optics.Traversal
import com.github.kotlinz.kotlinz.optics.andThen
import com.github.kotlinz.kotlinz.optics.get
import com.github.kotlinz.kotlinz.optics.getAll
import com.github.kotlinz.kotlinz.optics.list
import com.github.kotlinz.kotlinz.optics.modify
import com.github.kotlinz.kotlinz.optics.set
import io.kotest.core.spec.style.FunSpec

@GenerateLenses
data class TokenAccount(val id: Int, private val token: String) {
  val String.token: String get() = this
}

@GenerateLenses
data class Order(val items: List<LineItem>, private val reference: String)

private typealias Price = Int?

@GenerateLenses
data class LineItem(val sku: String, val price: Price) {
  val discountedPrice = LineItemLenses.price.get(this)?.div(2)
}

internal object Settings {
  @GenerateLenses
  data class Override(internal val `when`: String?, val enabled: Boolean)
}

@GenerateLenses
data class User(val name: String, val active: Boolean) {
  fun copy(name: String): User = User(name, false)
}

@GenerateLenses
data class Account(val id: Int, private val secret: String) {
  fun copy(id: String): Account = Account(id.toInt(), secret)
}

@GenerateLenses
data class Item(val id: Int, val name: String) {
  fun copy(name: String, id: Int): Item = error("Unexpected custom copy for $name ($id)")
}

@GenerateLenses
data class Coordinates(val x: Int, @get:JvmName("getUppercaseX") val X: Int)

@GenerateLenses
data class Person(val name: String)

class PersonLensesKt

@GenerateLenses
data class Domain(val com: String)

@GenerateLenses
data class AliasConflict(val KotlinzLens: String)

class GeneratedLensTest : FunSpec({
  test("generated properties can share the optics package root or lens import alias") {
    val original = Domain("a")

    check(DomainLenses.com.get(original) == "a")
    check(DomainLenses.com.set("b")(original) == Domain("b"))
    check(AliasConflictLenses.KotlinzLens.get(AliasConflict("a")) == "a")
  }

  test("generated lenses coexist with a class named after the JVM file facade") {
    val original = Person("Ann")

    check(PersonLenses.name.get(original) == "Ann")
    check(PersonLenses.name.set("Bob")(original) == Person("Bob"))
  }

  test("a member extension cannot expose a private constructor property") {
    val original = TokenAccount(1, "secret")

    check(TokenAccountLenses::class.java.declaredMethods.none { it.name == "getToken" })
    check(TokenAccountLenses.id.get(original) == 1)
    check(TokenAccountLenses.id.set(2)(original) == TokenAccount(2, "secret"))
  }

  test("generated lenses work for properties with colliding JVM getter names") {
    val original = Coordinates(1, 2)

    check(CoordinatesLenses.x.get(original) == 1)
    check(CoordinatesLenses.X.get(original) == 2)
    check(CoordinatesLenses.x.set(3)(original) == Coordinates(3, 2))
    check(CoordinatesLenses.X.set(4)(original) == Coordinates(1, 4))
  }

  test("generated setters preserve other fields when copy is overloaded") {
    val original = User("Ann", true)

    check(original.copy(name = "Bob") == User("Bob", false))
    check(UserLenses.name.set("Bob")(original) == User("Bob", true))
  }

  test("generated setters ignore incompatible copy overloads and preserve private fields") {
    val original = Account(1, "secret")

    check(AccountLenses.id.set(2)(original) == Account(2, "secret"))
  }

  test("generated setters use the data class copy when an overload reorders parameters") {
    val original = Item(1, "A")

    check(ItemLenses.id.set(2)(original) == Item(2, "A"))
    check(ItemLenses.name.set("B")(original) == Item(1, "B"))
  }

  test("generated lenses compose with a list traversal and preserve other fields") {
    val original = Order(listOf(LineItem("A", 12), LineItem("B", null)), "reference")
    val prices = OrderLenses.items andThen Traversal.list<LineItem, LineItem>() andThen LineItemLenses.price

    check(prices.getAll(original) == listOf(12, null))
    check(prices.modify { it?.plus(5) }(original) == original.copy(items = listOf(LineItem("A", 17), LineItem("B", null))))
    check(prices.modify { it?.plus(5) }(original.copy(items = emptyList())) == original.copy(items = emptyList()))
  }

  test("the generated nullable field lens accepts null as a replacement") {
    val lens: Lens<LineItem, LineItem, Int?, Int?> = LineItemLenses.price
    val item = LineItem("A", 12)
    check(lens.get(item) == 12)
    check(lens.set(null)(item) == LineItem("A", null))
  }

  test("private constructor properties and properties declared in the body are skipped") {
    check(OrderLenses::class.java.declaredMethods.none { it.name == "getReference" })
    check(LineItemLenses::class.java.declaredMethods.none { it.name == "getDiscountedPrice" })
  }

  test("nested internal classes and escaped property names work") {
    val original = Settings.Override(null, true)
    check(Settings_OverrideLenses.`when`.set("today")(original) == Settings.Override("today", true))
  }
})
