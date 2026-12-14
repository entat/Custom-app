package com.example.custom.core.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.example.custom.core.i18n.LanguageRepository
import org.json.JSONException
import com.example.custom.ui.theme.TransitCard as Card
import com.example.custom.ui.theme.TransitPalette
import com.example.custom.ui.theme.TransitShape
import com.example.custom.ui.theme.TransitButton as Button
import com.example.custom.ui.theme.TransitOutlinedButton as OutlinedButton
import com.example.custom.ui.theme.TransitIconButton as IconButton

private data class FeatureIdeaLabels(
    val title: String,
    val description: String,
    val ideaTitle: String,
    val behavior: String,
    val context: String,
    val add: String,
    val empty: String,
    val summary: String,
    val copy: String,
    val share: String,
    val copied: String,
    val delete: String,
    val limit: String,
    val loadError: String,
    val saveError: String,
    val behaviorPrefix: String,
    val contextPrefix: String
) {
    companion object {
        fun forLanguage(hebrew: Boolean) = if (hebrew) {
            FeatureIdeaLabels(
                title = "רעיונות לפיצ׳רים",
                description = "שמור כל רעיון בצורה מסודרת: שם קצר, מה הפיצ׳ר יעשה ומתי או איפה הוא רלוונטי. אפשר להעתיק או לשתף סיכום מוכן.",
                ideaTitle = "שם קצר לרעיון",
                behavior = "מה הפיצ׳ר אמור לעשות?",
                context = "מתי או איפה הוא אמור לפעול? (לא חובה)",
                add = "שמור רעיון",
                empty = "עדיין אין רעיונות שמורים.",
                summary = "הרעיונות שלך",
                copy = "העתק סיכום",
                share = "שתף סיכום",
                copied = "סיכום הרעיונות הועתק",
                delete = "מחק רעיון",
                limit = "אפשר לשמור עד 100 רעיונות. מחק רעיון כדי לפנות מקום.",
                loadError = "לא ניתן לקרוא את הרעיונות השמורים. הם נשארו ללא שינוי.",
                saveError = "לא ניתן לשמור את הרעיון. נסה שוב.",
                behaviorPrefix = "מה לעשות",
                contextPrefix = "מתי / איפה"
            )
        } else {
            FeatureIdeaLabels(
                title = "Feature ideas",
                description = "Save each idea neatly: a short name, what it should do, and when or where it applies. Copy or share a ready-to-send summary.",
                ideaTitle = "Short idea title",
                behavior = "What should the feature do?",
                context = "When or where should it apply? (optional)",
                add = "Save idea",
                empty = "No saved ideas yet.",
                summary = "Your ideas",
                copy = "Copy summary",
                share = "Share summary",
                copied = "Ideas summary copied",
                delete = "Delete idea",
                limit = "You can save up to 100 ideas. Delete an idea to make room.",
                loadError = "Could not read saved ideas. They have been left unchanged.",
                saveError = "Could not save the idea. Please try again.",
                behaviorPrefix = "Behavior",
                contextPrefix = "When / where"
            )
        }
    }
}

@Composable
internal fun FeatureIdeasSettings() {
    val context = LocalContext.current
    val language by LanguageRepository.language.collectAsState()
    val labels = FeatureIdeaLabels.forLanguage(LanguageRepository.isHebrew(language))
    val ideaTextStyle = MaterialTheme.typography.bodyLarge.copy(
        textDirection = TextDirection.Content,
        textAlign = TextAlign.Start
    )
    var ideas by remember { mutableStateOf(emptyList<FeatureIdea>()) }
    var title by remember { mutableStateOf("") }
    var behavior by remember { mutableStateOf("") }
    var ideaContext by remember { mutableStateOf("") }
    var loadFailed by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    LaunchedEffect(context) {
        try {
            ideas = FeatureIdeasRepository.load(context)
        } catch (_: JSONException) {
            loadFailed = true
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(labels.description, style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(
            value = title,
            onValueChange = { title = it; message = "" },
            label = { Text(labels.ideaTitle) },
            singleLine = true,
            textStyle = ideaTextStyle,
            enabled = !loadFailed,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = behavior,
            onValueChange = { behavior = it; message = "" },
            label = { Text(labels.behavior) },
            minLines = 2,
            maxLines = 4,
            textStyle = ideaTextStyle,
            enabled = !loadFailed,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = ideaContext,
            onValueChange = { ideaContext = it; message = "" },
            label = { Text(labels.context) },
            minLines = 1,
            maxLines = 3,
            textStyle = ideaTextStyle,
            enabled = !loadFailed,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                val newIdea = FeatureIdea(
                    title = title.trim(),
                    behavior = behavior.trim(),
                    context = ideaContext.trim()
                )
                when {
                    newIdea.title.isEmpty() -> message = labels.ideaTitle
                    newIdea.behavior.isEmpty() -> message = labels.behavior
                    ideas.size >= FeatureIdeasRepository.MAX_IDEAS -> message = labels.limit
                    else -> {
                        val saved = persist(context, ideas + newIdea, { ideas = it }, { message = labels.saveError })
                        if (saved) {
                            title = ""
                            behavior = ""
                            ideaContext = ""
                            message = ""
                        }
                    }
                }
            },
            enabled = !loadFailed,
            modifier = Modifier.fillMaxWidth(),
            shape = TransitShape
        ) {
            Text(labels.add)
        }

        if (loadFailed) {
            Text(labels.loadError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        } else if (ideas.isEmpty()) {
            Text(labels.empty, style = MaterialTheme.typography.bodySmall)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { copySummary(context, ideas, labels) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(labels.copy)
                }
                Button(
                    onClick = { shareSummary(context, ideas, labels) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(labels.share)
                }
            }
            Text("${labels.summary} (${ideas.size})", style = MaterialTheme.typography.titleSmall)
            ideas.forEachIndexed { index, idea ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = TransitPalette.surface
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 10.dp, top = 8.dp, end = 2.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                "${index + 1}. ${idea.title}",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    textDirection = TextDirection.Content,
                                    textAlign = TextAlign.Start
                                )
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    "${labels.behaviorPrefix}:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    idea.behavior,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        textDirection = TextDirection.Content,
                                        textAlign = TextAlign.Start
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (idea.context.isNotBlank()) {
                                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        "${labels.contextPrefix}:",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        idea.context,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            textDirection = TextDirection.Content,
                                            textAlign = TextAlign.Start
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = {
                                val updated = ideas.filterIndexed { itemIndex, _ -> itemIndex != index }
                                persist(context, updated, { ideas = it }, { message = labels.saveError })
                            },
                            enabled = !loadFailed
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = labels.delete,
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        }
        if (message.isNotBlank()) {
            Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun persist(
    context: Context,
    updated: List<FeatureIdea>,
    onSuccess: (List<FeatureIdea>) -> Unit,
    onFailure: () -> Unit
): Boolean {
    try {
        FeatureIdeasRepository.save(context, updated)
        onSuccess(updated)
        return true
    } catch (_: Exception) {
        onFailure()
        return false
    }
}

private fun buildSummary(ideas: List<FeatureIdea>, labels: FeatureIdeaLabels): String =
    buildString {
        appendLine(labels.title)
        ideas.forEachIndexed { index, idea ->
            appendLine()
            appendLine("${index + 1}. ${idea.title}")
            appendLine("  ${labels.behaviorPrefix}: ${idea.behavior}")
            if (idea.context.isNotBlank()) appendLine("  ${labels.contextPrefix}: ${idea.context}")
        }
    }.trim()

private fun copySummary(context: Context, ideas: List<FeatureIdea>, labels: FeatureIdeaLabels) {
    val text = buildSummary(ideas, labels)
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(labels.title, text))
    Toast.makeText(context, labels.copied, Toast.LENGTH_SHORT).show()
}

private fun shareSummary(context: Context, ideas: List<FeatureIdea>, labels: FeatureIdeaLabels) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, buildSummary(ideas, labels))
    }
    context.startActivity(Intent.createChooser(sendIntent, labels.title))
}
