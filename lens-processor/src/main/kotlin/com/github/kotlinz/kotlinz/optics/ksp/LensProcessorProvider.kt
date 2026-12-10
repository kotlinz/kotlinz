package com.github.kotlinz.kotlinz.optics.ksp

import com.google.devtools.ksp.getVisibility
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.processing.SymbolProcessorProvider
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSClassDeclaration
import com.google.devtools.ksp.symbol.KSDeclaration
import com.google.devtools.ksp.symbol.KSPropertyDeclaration
import com.google.devtools.ksp.symbol.Modifier
import com.google.devtools.ksp.symbol.Origin
import com.google.devtools.ksp.symbol.Visibility

class LensProcessorProvider : SymbolProcessorProvider {
  override fun create(environment: SymbolProcessorEnvironment): SymbolProcessor = LensProcessor(environment)
}

private class LensProcessor(private val environment: SymbolProcessorEnvironment) : SymbolProcessor {
  override fun process(resolver: Resolver): List<KSAnnotated> {
    resolver.getSymbolsWithAnnotation("$opticsPackage.GenerateLenses").forEach { symbol ->
      if (symbol is KSClassDeclaration && Modifier.DATA in symbol.modifiers) {
        processModel(symbol, resolver)
      } else {
        environment.logger.error("@GenerateLenses requires a data class.", symbol)
      }
    }
    return emptyList()
  }

  private fun processModel(model: KSClassDeclaration, resolver: Resolver) {
    val scopes = generateSequence<KSDeclaration>(model) { it.parentDeclaration }.toList()
    val constructor = model.primaryConstructor
    val file = model.containingFile
    if (file == null || constructor == null || scopes.any { !it.isAccessible() } || !constructor.isAccessible()) {
      environment.logger.error("@GenerateLenses requires an accessible data class and primary constructor.", model)
      return
    }
    if (model.typeParameters.isNotEmpty()) {
      environment.logger.error("@GenerateLenses does not support generic data classes.", model)
      return
    }

    val packageName = model.packageName.asString()
    val names = scopes.asReversed().map { it.simpleName.asString() }
    val objectName = names.joinToString("_") + "Lenses"
    val generatedName = listOf(packageName, objectName).filter { it.isNotEmpty() }.joinToString(".")
    if (resolver.getClassDeclarationByName(resolver.getKSNameFromString(generatedName)) != null ||
      !generatedNames.add(generatedName)
    ) {
      environment.logger.error("@GenerateLenses cannot generate $generatedName because the name is already in use.", model)
      return
    }

    val constructorNames = constructor.parameters.mapNotNull { it.name?.asString() }.toSet()
    val properties = model.declarations.filterIsInstance<KSPropertyDeclaration>()
      .filter { it.simpleName.asString() in constructorNames && it.isAccessible() }.toList()
    val suppliedNames = properties.map { it.simpleName.asString() }.toSet()
    if (suppliedNames.isNotEmpty() && suppliedNames != constructorNames && model.hasCopyOverload(suppliedNames)) {
      environment.logger.error(
        "@GenerateLenses cannot disambiguate a copy overload with inaccessible constructor properties.",
        model,
      )
      return
    }
    val visibility = if ((scopes + constructor).any { it.getVisibility() == Visibility.INTERNAL }) "internal" else "public"
    val sourceType = (packageName.split('.').filter { it.isNotEmpty() } + names).joinToString(".") { it.escaped() }
    environment.codeGenerator.createNewFile(Dependencies(false, file), packageName, objectName)
      .bufferedWriter().use { it.write(renderLenses(packageName, objectName, sourceType, visibility, properties)) }
  }

  private val generatedNames = mutableSetOf<String>()
}

private fun KSClassDeclaration.hasCopyOverload(suppliedNames: Set<String>): Boolean =
  getAllFunctions().any { function ->
    function.simpleName.asString() == "copy" && function.origin != Origin.SYNTHETIC &&
      function.extensionReceiver == null && function.isAccessible() &&
      function.parameters.mapNotNull { it.name?.asString() }.containsAll(suppliedNames) &&
      function.parameters.all { it.name?.asString() in suppliedNames || it.hasDefault || it.isVararg }
  }

private fun renderLenses(
  packageName: String,
  objectName: String,
  sourceType: String,
  visibility: String,
  properties: List<KSPropertyDeclaration>,
): String = buildString {
  if (packageName.isNotEmpty()) {
    appendLine("package " + packageName.split('.').joinToString(".") { it.escaped() })
    appendLine()
  }
  appendLine("$visibility object ${objectName.escaped()} {")
  val members = properties.map { it.simpleName.asString().escaped() }
  properties.forEach { property ->
    val member = property.simpleName.asString().escaped()
    val memberVisibility = if (property.getVisibility() == Visibility.INTERNAL) "internal" else "public"
    appendLine("  $memberVisibility val $member = fieldLens(")
    appendLine("    get = { source: $sourceType -> source.$member },")
    appendLine("    set = { source, value ->")
    appendLine("      source.copy(")
    members.forEach { argument ->
      val value = if (argument == member) "value" else "source.$argument"
      appendLine("        $argument = $value,")
    }
    appendLine("      )")
    appendLine("    },")
    appendLine("  )")
  }
  appendLine("}")
  appendLine()
  appendLine("private fun <S, A> fieldLens(get: (S) -> A, set: (S, A) -> S): $opticsPackage.Lens<S, S, A, A> =")
  appendLine("  $opticsPackage.Lens(get, set)")
}

private fun KSDeclaration.isAccessible(): Boolean =
  getVisibility() in setOf(Visibility.PUBLIC, Visibility.INTERNAL)

private fun String.escaped(): String = "`$this`"

private const val opticsPackage = "com.github.kotlinz.kotlinz.optics"
