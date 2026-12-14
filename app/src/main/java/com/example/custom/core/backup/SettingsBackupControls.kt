package com.example.custom.core.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.custom.core.i18n.LanguageRepository
import com.example.custom.features.night.NightModeConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun SettingsBackupControls() {
    val context = LocalContext.current
    val lang by LanguageRepository.language.collectAsState()
    val he = LanguageRepository.isHebrew(lang)
    val scope = rememberCoroutineScope()
    var draft by remember { mutableStateOf<SettingsBackup.Preview?>(null) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun run(failure: String, action: suspend () -> Unit) {
        busy = true
        status = ""
        scope.launch {
            try { action() } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { status = failure } finally { busy = false }
        }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) run(if (he) "לא ניתן לשמור את הקובץ" else "Could not save the file") {
            withContext(Dispatchers.IO) {
                val text = SettingsBackup.capture(context).serialize()
                requireNotNull(context.contentResolver.openOutputStream(uri)).use { it.write(text.toByteArray()) }
            }
            status = if (he) "ההגדרות נשמרו" else "Settings saved"
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) run(if (he) "קובץ ההגדרות אינו תקין או שאינו נתמך" else "Invalid or unsupported settings file") {
            draft = null
            draft = withContext(Dispatchers.IO) {
                requireNotNull(context.contentResolver.openInputStream(uri)).use(SettingsBackup::read)
            }
        }
    }

    Text(if (he) "גיבוי הגדרות" else "Settings backup", style = MaterialTheme.typography.titleSmall)
    Text(if (he) "הקובץ כולל כללי אפליקציות, בלי מיקום, הרשאות או נתוני שימוש. בחר איפה לשמור אותו."
        else "Includes app rules, not location, permissions or usage data. Choose where to save it.")
    OutlinedButton(enabled = !busy, onClick = { export.launch("custom-hub-settings.txt") }, modifier = Modifier.fillMaxWidth()) {
        Text(if (he) "ייצוא הגדרות" else "Export settings")
    }
    OutlinedButton(enabled = !busy, onClick = { restore.launch(arrayOf("text/plain", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) {
        Text(if (he) "פתיחת קובץ גיבוי" else "Open backup file")
    }
    draft?.let { v ->
        Text(if (he) "סקירה לפני החלפת ההגדרות" else "Review before replacing settings", style = MaterialTheme.typography.titleMedium)
        val start = NightModeConfig.formatMinutes(v.number("night.start"))
        val end = NightModeConfig.formatMinutes(v.number("night.end"))
        val facebook = v.number("facebook.limit")
        Text(if (he) "מצב לילה: $start עד $end. מגבלת פייסבוק: $facebook דקות."
            else "Night Mode: $start to $end. Facebook limit: $facebook minutes.")
        Text(v.serialize().lineSequence().filterNot { it.startsWith("version=") }.joinToString("\n"),
            style = MaterialTheme.typography.bodySmall)
        Button(enabled = !busy, onClick = {
            run(if (he) "השחזור לא הושלם. בדוק שמצב שבת ומצב לילה אינם פעילים."
                else "Restore did not finish. Check that Shabbat and Night Mode are inactive.") {
                withContext(Dispatchers.IO) { SettingsBackup.apply(context, v) }
                draft = null
                status = if (he) "ההגדרות שוחזרו" else "Settings restored"
            }
        }) { Text(if (he) "החלף הגדרות" else "Replace settings") }
        OutlinedButton(enabled = !busy, onClick = { draft = null }) { Text(if (he) "ביטול" else "Cancel") }
    }
    if (status.isNotBlank()) Text(status)
}
