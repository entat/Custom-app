package com.example.custom.core.settings

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class FeatureIdea(
    val title: String,
    val behavior: String,
    val context: String
)

object FeatureIdeasRepository {
    private const val PREFS_NAME = "feature_ideas"
    private const val KEY_IDEAS = "ideas"
    const val MAX_IDEAS = 100

    fun load(context: Context): List<FeatureIdea> {
        val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_IDEAS, null)
            ?: return emptyList()
        val json = JSONArray(saved)
        return List(json.length()) { index ->
            val item = json.getJSONObject(index)
            FeatureIdea(
                title = item.getString("title"),
                behavior = item.getString("behavior"),
                context = item.optString("context")
            )
        }
    }

    fun save(context: Context, ideas: List<FeatureIdea>) {
        require(ideas.size <= MAX_IDEAS)
        val json = JSONArray()
        ideas.forEach { idea ->
            json.put(
                JSONObject()
                    .put("title", idea.title)
                    .put("behavior", idea.behavior)
                    .put("context", idea.context)
            )
        }
        check(
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_IDEAS, json.toString())
                .commit()
        ) { "Could not persist feature ideas" }
    }
}
