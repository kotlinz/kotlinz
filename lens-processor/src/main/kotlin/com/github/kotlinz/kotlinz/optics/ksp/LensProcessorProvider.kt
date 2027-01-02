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
import com.google.devtools.ksp.symbol.KSType
import com.google.devtools.ksp.symbol.KSTypeAlias
import com.google.devtools.ksp.symbol.KSTypeParameter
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

    val propertiesByName = model.declarations.filterIsInstance<KSPropertyDeclaration>()
      .filter { it.extensionReceiver == null && it.isAccessible() && !it.hasProhibitedRead() }
      .associateBy { it.simpleName.asString() }
    val properties = constructor.parameters.mapNotNull { propertiesByName[it.name?.asString()] }
    val useNamedArguments = properties.size != constructor.parameters.size
    if (useNamedArguments && properties.isNotEmpty() && model.hasCopyOverload(properties)) {
      environment.logger.error(
        "@GenerateLenses cannot disambiguate a copy overload with inaccessible constructor properties.",
        model,
      )
      return
    }
    val visibility = if ((scopes + constructor).any { it.getVisibility() == Visibility.INTERNAL }) "internal" else "public"
    val sourceType = (packageName.split('.').filter { it.isNotEmpty() } + names).joinToString(".") { it.escaped() }
    environment.codeGenerator.createNewFile(Dependencies(false, file), packageName, objectName)
      .bufferedWriter().use {
        val markers = model.optInMarkers()
        it.write(renderLenses(packageName, objectName, sourceType, visibility, markers, properties, useNamedArguments))
      }
  }

  private val generatedNames = mutableSetOf<String>()
}

private fun KSType.optInMarkers(): List<String> {
  val type = declaration
  val expanded = if (type is KSTypeAlias) type.type.resolve().optInMarkers() else emptyList()
  return type.optInMarkers() + expanded + arguments.flatMap { it.type?.resolve()?.optInMarkers().orEmpty() }
}

private fun KSDeclaration.optInMarkers(): List<String> =
  annotations.map { it.annotationType.resolve().declaration }
    .filter { marker ->
      marker.annotations.any { it.annotationType.resolve().declaration.qualifiedName?.asString() == "kotlin.RequiresOptIn" }
    }
    .mapNotNull { it.qualifiedName?.asString() }
    .toList()

private fun KSClassDeclaration.hasCopyOverload(properties: List<KSPropertyDeclaration>): Boolean {
  val arguments = properties.associateBy { it.simpleName.asString() }
  return getAllFunctions().any { function ->
    function.simpleName.asString() == "copy" && function.origin != Origin.SYNTHETIC &&
      function.extensionReceiver == null && function.isAccessible() &&
      function.parameters.mapNotNull { it.name?.asString() }.containsAll(arguments.keys) &&
      function.parameters.all { parameter ->
        val argument = arguments[parameter.name?.asString()]
        if (argument == null) parameter.hasDefault || parameter.isVararg
        else parameter.type.resolve().accepts(argument.type.resolve())
      }
  }
}

private fun KSType.accepts(argument: KSType): Boolean =
  isError || argument.isError || isAssignableFrom(argument) || containsTypeParameter()

private fun KSType.containsTypeParameter(): Boolean =
  declaration is KSTypeParameter || arguments.any { it.type?.resolve()?.containsTypeParameter() == true }

private fun renderLenses(
  packageName: String,
  objectName: String,
  sourceType: String,
  visibility: String,
  optInMarkers: List<String>,
  properties: List<KSPropertyDeclaration>,
  useNamedArguments: Boolean,
): String = buildString {
  if (packageName.isNotEmpty()) {
    appendLine("package " + packageName.split('.').joinToString(".") { it.escaped() })
    appendLine()
  }
  val names = properties.map { it.simpleName.asString() }
  val lensAlias = generateSequence("KotlinzLens") { "${it}_" }
    .first { it !in names && it.escaped() != sourceType.substringBefore('.') }
  appendLine("import $opticsPackage.Lens as $lensAlias")
  appendLine()
  appendOptIns(optInMarkers, properties)
  appendLine("$visibility object ${objectName.escaped()} {")
  val members = names.map { it.escaped() }
  // Internal getters can have a module suffix after '$'.
  val getterNames = names.map { it.jvmGetterName().substringBefore('$') }
  val getterCounts = getterNames.groupingBy { it }.eachCount()
  properties.forEachIndexed { index, property ->
    val member = members[index]
    val memberVisibility = if (property.getVisibility() == Visibility.INTERNAL) "internal" else "public"
    if (getterCounts.getValue(getterNames[index]) > 1) {
      appendLine("  @get:kotlin.jvm.JvmName(\"lensGetter$index\")")
    }
    appendLine("  $memberVisibility val $member = fieldLens(")
    appendLine("    get = { source: $sourceType -> source.$member },")
    appendLine("    set = { source, value ->")
    appendLine("      source.copy(")
    members.forEach { argument ->
      val value = if (argument == member) "value" else "source.$argument"
      val prefix = if (useNamedArguments) "$argument = " else ""
      appendLine("        $prefix$value,")
    }
    appendLine("      )")
    appendLine("    },")
    appendLine("  )")
  }
  appendLine()
  appendLine("  private fun <S, A> fieldLens(get: (S) -> A, set: (S, A) -> S): $lensAlias<S, S, A, A> =")
  appendLine("    $lensAlias(get, set)")
  appendLine("}")
}

private fun StringBuilder.appendOptIns(modelMarkers: List<String>, properties: List<KSPropertyDeclaration>) {
  fun String.qualifiedName() = split('.').joinToString(".") { it.escaped() }

  modelMarkers.forEach { appendLine("@${it.qualifiedName()}") }
  val typeMarkers = properties.flatMap { it.type.resolve().optInMarkers() }.toSet() - modelMarkers
  if (typeMarkers.isNotEmpty()) {
    val markers = typeMarkers.joinToString(", ") { "${it.qualifiedName()}::class" }
    appendLine("@kotlin.OptIn($markers)")
  }
}

private fun String.jvmGetterName(): String =
  if (startsWith("is") && length > 2 && this[2] !in 'a'..'z') this
  else "get" + replaceFirstChar { if (it in 'a'..'z') it.uppercaseChar() else it }

private fun KSDeclaration.isAccessible(): Boolean =
  getVisibility() in setOf(Visibility.PUBLIC, Visibility.INTERNAL)

private fun KSPropertyDeclaration.hasProhibitedRead(): Boolean =
  hasProhibitedDeprecation() || getter?.hasProhibitedDeprecation() == true

private fun KSAnnotated.hasProhibitedDeprecation(): Boolean {
  val deprecated = annotations.firstOrNull {
    it.annotationType.resolve().declaration.qualifiedName?.asString() == "kotlin.Deprecated"
  } ?: return false
  val level = deprecated.arguments.firstOrNull { it.name?.asString() == "level" }?.value as? KSClassDeclaration
  return level?.simpleName?.asString() in setOf("ERROR", "HIDDEN")
}

private fun String.escaped(): String = "`$this`"

private const val opticsPackage = "com.github.kotlinz.kotlinz.optics"
