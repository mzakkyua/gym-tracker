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
import java.time.DayOfWeek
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

    fun weekdayShortLabel(dayOfWeek: DayOfWeek, language: AppLanguage): String = when (language) {
        AppLanguage.INDONESIAN -> when (dayOfWeek) {
            DayOfWeek.MONDAY -> "Sen"
            DayOfWeek.TUESDAY -> "Sel"
            DayOfWeek.WEDNESDAY -> "Rab"
            DayOfWeek.THURSDAY -> "Kam"
            DayOfWeek.FRIDAY -> "Jum"
            DayOfWeek.SATURDAY -> "Sab"
            DayOfWeek.SUNDAY -> "Min"
        }
        AppLanguage.ENGLISH -> when (dayOfWeek) {
            DayOfWeek.MONDAY -> "Mon"
            DayOfWeek.TUESDAY -> "Tue"
            DayOfWeek.WEDNESDAY -> "Wed"
            DayOfWeek.THURSDAY -> "Thu"
            DayOfWeek.FRIDAY -> "Fri"
            DayOfWeek.SATURDAY -> "Sat"
            DayOfWeek.SUNDAY -> "Sun"
        }
    }

    fun formatMinutesDuration(activeDurationSeconds: Long, language: AppLanguage): String {
        val safe = activeDurationSeconds.coerceAtLeast(0L)
        val totalMinutes = safe / 60L
        return if (language == AppLanguage.INDONESIAN) {
            when {
                totalMinutes == 0L && safe > 0L -> "<1 mnt"
                totalMinutes < 60L -> "$totalMinutes mnt"
                else -> {
                    val hrs = totalMinutes / 60L
                    val mins = totalMinutes % 60L
                    if (mins == 0L) "${hrs}j" else "${hrs}j ${mins}m"
                }
            }
        } else {
            when {
                totalMinutes == 0L && safe > 0L -> "<1 min"
                totalMinutes < 60L -> "$totalMinutes min"
                else -> {
                    val hrs = totalMinutes / 60L
                    val mins = totalMinutes % 60L
                    if (mins == 0L) "${hrs}h" else "${hrs}h ${mins}m"
                }
            }
        }
    }

    /**
     * Translates pure-domain validation error reasons (from `SetInputValidator`,
     * `HistoryDateTimeValidator`, etc.) into Bahasa Indonesia when active, keeping domain logic
     * and existing JVM tests locale-independent.
     */
    fun localizeDomainError(reason: String, language: AppLanguage): String {
        if (language == AppLanguage.ENGLISH) return reason
        return when (reason) {
            "Enter weight." -> "Masukkan beban."
            "Weight cannot be negative." -> "Beban tidak boleh negatif."
            "Invalid weight format." -> "Format beban tidak valid."
            "Use at most 2 decimal places." -> "Gunakan maksimal 2 angka desimal."
            "Invalid weight value." -> "Nilai beban tidak valid."
            "Weight value is too large." -> "Nilai beban terlalu besar."
            "Enter reps." -> "Masukkan repetisi."
            "Enter a whole number for reps." -> "Masukkan angka bulat untuk repetisi."
            "Reps must be greater than 0." -> "Repetisi harus lebih dari 0."
            "Reps value is too large." -> "Nilai repetisi terlalu besar."
            "Enter added weight." -> "Masukkan beban tambahan."
            "Added weight must be greater than 0." -> "Beban tambahan harus lebih dari 0."
            "Enter assisted weight." -> "Masukkan beban bantuan."
            "Assisted weight must be greater than 0." -> "Beban bantuan harus lebih dari 0."
            "Enter duration." -> "Masukkan durasi."
            "Use mm:ss or seconds." -> "Gunakan format mm:ss atau detik."
            "Seconds must be 00–59." -> "Detik harus antara 00–59."
            "Duration must be at least 1 second." -> "Durasi minimal 1 detik."
            "Duration is too large." -> "Durasi terlalu besar."
            "Additional weight cannot be negative." -> "Beban tambahan tidak boleh negatif."
            "Future dates are not allowed." -> "Tanggal di masa depan tidak diizinkan."
            "Future dates and times are not allowed." -> "Tanggal dan waktu di masa depan tidak diizinkan."
            "End time cannot be before start time. Enable 'Ends next day' for midnight-crossing sessions." ->
                "Waktu selesai tidak boleh sebelum waktu mulai. Aktifkan 'Berakhir besok' untuk sesi lewat tengah malam."
            "Category name cannot be empty." -> "Nama category tidak boleh kosong."
            "A category with this name already exists." -> "Category dengan nama ini sudah ada."
            "Failed to create category." -> "Gagal membuat category."
            "Failed to save category." -> "Gagal menyimpan category."
            "Failed to load categories." -> "Gagal memuat daftar category."
            "Failed to update category order." -> "Gagal memperbarui urutan category."
            "Failed to delete category." -> "Gagal menghapus category."
            "Exercise name cannot be empty." -> "Nama exercise tidak boleh kosong."
            "This exercise name is already used or reserved." -> "Nama exercise ini sudah digunakan atau dipesan."
            "Failed to create exercise." -> "Gagal membuat exercise."
            "Failed to save exercise." -> "Gagal menyimpan exercise."
            "Failed to load exercises." -> "Gagal memuat daftar exercise."
            "Failed to archive exercise." -> "Gagal mengarsipkan exercise."
            "Failed to restore exercise." -> "Gagal memulihkan exercise."
            "Failed to delete exercise." -> "Gagal menghapus exercise."
            "Plan name cannot be empty." -> "Nama plan tidak boleh kosong."
            "A workout plan requires at least 1 exercise." -> "Workout plan membutuhkan minimal 1 exercise."
            "Failed to load workout plan." -> "Gagal memuat workout plan."
            "Failed to save workout plan." -> "Gagal menyimpan workout plan."
            "Failed to load workout plans." -> "Gagal memuat daftar workout plan."
            "Failed to archive plan." -> "Gagal mengarsipkan plan."
            "Failed to restore plan." -> "Gagal memulihkan plan."
            "Failed to delete plan." -> "Gagal menghapus plan."
            "Workout plan not found." -> "Workout plan tidak ditemukan."
            "Rest timer finished!" -> "Waktu istirahat selesai!"
            "Set removed." -> "Set dihapus."
            "Fix invalid input values highlighted in your sets before saving." ->
                "Perbaiki nilai input yang tidak valid pada set sebelum menyimpan."
            "Select a date range to export." -> "Pilih rentang tanggal untuk diekspor."
            "Select a workout plan to export." -> "Pilih workout plan untuk diekspor."
            "Select an exercise to export." -> "Pilih exercise untuk diekspor."
            "Creating automatic backup..." -> "Membuat backup otomatis..."
            "Creating manual backup..." -> "Membuat manual backup..."
            "Validating backup archive..." -> "Memvalidasi arsip backup..."
            "Creating Safety Backup & restoring..." -> "Membuat Safety Backup & memulihkan data..."
            "Exporting Excel workbook..." -> "Mengekspor file Excel..."
            "Exporting CSV ZIP..." -> "Mengekspor CSV ZIP..."
            "Resetting all workout data..." -> "Menghapus seluruh data latihan..."
            "All workout data and automatic backups deleted. App Settings preserved." ->
                "Semua data latihan dan backup otomatis dihapus. App Settings dipertahankan."
            else -> localizePatternedMessage(reason)
        }
    }

    private fun localizePatternedMessage(reason: String): String {
        Regex("""^Category "(.+)" created\.$""").matchEntire(reason)?.let {
            return "Category \"${it.groupValues[1]}\" dibuat."
        }
        Regex("""^Category renamed to "(.+)"\.$""").matchEntire(reason)?.let {
            return "Nama category diubah menjadi \"${it.groupValues[1]}\"."
        }
        Regex("""^Category "(.+)" deleted\.$""").matchEntire(reason)?.let {
            return "Category \"${it.groupValues[1]}\" dihapus."
        }
        Regex("""^Exercise "(.+)" created\.$""").matchEntire(reason)?.let {
            return "Exercise \"${it.groupValues[1]}\" dibuat."
        }
        Regex("""^Exercise "(.+)" updated\.$""").matchEntire(reason)?.let {
            return "Exercise \"${it.groupValues[1]}\" diperbarui."
        }
        Regex("""^"(.+)" archived\.$""").matchEntire(reason)?.let {
            return "\"${it.groupValues[1]}\" diarsipkan."
        }
        Regex("""^"(.+)" restored\.$""").matchEntire(reason)?.let {
            return "\"${it.groupValues[1]}\" dipulihkan."
        }
        Regex("""^"(.+)" deleted permanently\.$""").matchEntire(reason)?.let {
            return "\"${it.groupValues[1]}\" dihapus permanen."
        }
        Regex("""^Plan "(.+)" archived\.$""").matchEntire(reason)?.let {
            return "Plan \"${it.groupValues[1]}\" diarsipkan."
        }
        Regex("""^Plan "(.+)" restored\.$""").matchEntire(reason)?.let {
            return "Plan \"${it.groupValues[1]}\" dipulihkan."
        }
        Regex("""^Plan "(.+)" deleted permanently\.$""").matchEntire(reason)?.let {
            return "Plan \"${it.groupValues[1]}\" dihapus permanen."
        }
        Regex("""^Default rest timer set to (.+)\.$""").matchEntire(reason)?.let {
            return "Durasi default rest timer diatur ke ${it.groupValues[1]}."
        }
        Regex("""^Automatic backup saved \((\d+) of (\d+) stored\)\.$""").matchEntire(reason)?.let {
            return "Backup otomatis tersimpan (${it.groupValues[1]} dari ${it.groupValues[2]} tersimpan)."
        }
        Regex("""^Automatic backup failed: (.+)$""").matchEntire(reason)?.let {
            return "Backup otomatis gagal: ${it.groupValues[1]}"
        }
        Regex("""^Manual backup saved \((\d+) sessions · (\d+) KB\)\.$""").matchEntire(reason)?.let {
            return "Manual backup tersimpan (${it.groupValues[1]} sesi · ${it.groupValues[2]} KB)."
        }
        Regex("""^Restore complete \((\d+) sessions · (\d+) plans\)\. Draft and Settings unchanged\.$""").matchEntire(reason)?.let {
            return "Restore selesai (${it.groupValues[1]} sesi · ${it.groupValues[2]} plan). Draft dan Settings tidak berubah."
        }
        Regex("""^(.+) exported \((\d+) rows\)\.$""").matchEntire(reason)?.let {
            return "${it.groupValues[1]} diekspor (${it.groupValues[2]} baris)."
        }
        Regex("""^Workout saved, but automatic backup failed \((.+)\)\. Retry scheduled\.$""").matchEntire(reason)?.let {
            return "Latihan tersimpan, tetapi backup otomatis gagal (${it.groupValues[1]}). Percobaan ulang dijadwalkan."
        }
        return reason
    }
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
