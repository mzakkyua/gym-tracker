package com.cycoel.gymtracker.core.i18n

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.cycoel.gymtracker.domain.model.AppLanguage
import java.util.Locale

/**
 * Provides runtime in-app Indonesian / English localization without Activity restart or AppCompat
 * dependency (PRD §5.17, §6; ENG-35).
 *
 * Uses [LocalizedContextWrapper] so `stringResource(...)` resolves the active [AppLanguage]
 * immediately while `startActivity(...)` and `contentResolver` continue delegating cleanly to the
 * host Activity context (preserving Android SAF and System Settings intents).
 */
object AppLocaleManager {

    @Suppress("DEPRECATION")
    fun javaLocale(language: AppLanguage): Locale = when (language) {
        // Use legacy "in" / "ID" language code so Android AAPT2 resource qualifier `values-in`
        // resolves identically across API 26–36 as well as java.time DateTimeFormatter.
        AppLanguage.INDONESIAN -> Locale("in", "ID")
        AppLanguage.ENGLISH -> Locale.ENGLISH
    }

    fun localizedContext(base: Context, language: AppLanguage): Context {
        val locale = javaLocale(language)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLocales(LocaleList(locale))
        val confCtx = base.createConfigurationContext(config)
        return LocalizedContextWrapper(base = base, localized = confCtx)
    }

    /**
     * Quick helper for lightweight bilingual strings (e.g., unit/plural labels or formatted messages)
     * alongside Android `strings.xml` / `values-in/strings.xml` resources.
     */
    fun pick(language: AppLanguage, id: String, en: String): String =
        if (language == AppLanguage.INDONESIAN) id else en
}

private class LocalizedContextWrapper(
    base: Context,
    private val localized: Context,
) : ContextWrapper(base) {
    override fun getResources(): Resources = localized.resources
    override fun getAssets(): AssetManager = localized.assets
}

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.INDONESIAN }
val LocalAppLocale = staticCompositionLocalOf { AppLocaleManager.javaLocale(AppLanguage.INDONESIAN) }

@Composable
fun ProvideAppLocale(
    language: AppLanguage,
    content: @Composable () -> Unit,
) {
    val baseContext = LocalContext.current
    val localizedContext = remember(baseContext, language) {
        AppLocaleManager.localizedContext(baseContext, language)
    }
    val javaLocale = remember(language) { AppLocaleManager.javaLocale(language) }
    val localizedConfig = localizedContext.resources.configuration

    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides localizedConfig,
        LocalAppLanguage provides language,
        LocalAppLocale provides javaLocale,
        content = content,
    )
}

@Composable
fun tr(id: String, en: String): String =
    if (LocalAppLanguage.current == AppLanguage.INDONESIAN) id else en
