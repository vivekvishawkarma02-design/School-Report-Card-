package com.example.ui

/**
 * Hindi-friendly label helper.
 * When [isHindi] is true, shows crisp Hindi-first label (with familiar English term where helpful);
 * when false, shows clean English label.
 */
internal fun p10Label(isHindi: Boolean, hindi: String, english: String): String =
    if (isHindi) hindi else english

fun standardLanguageToggleLabel(isHindi: Boolean): String =
    if (isHindi) "हिं / EN" else "EN / हिं"
