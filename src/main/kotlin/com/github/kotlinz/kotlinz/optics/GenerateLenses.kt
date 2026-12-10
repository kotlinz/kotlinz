package com.github.kotlinz.kotlinz.optics

/** Generates a same-package object containing lenses for accessible data class constructor properties. */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.SOURCE)
annotation class GenerateLenses
