package com.tmwrath.evokb

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object KeywordSoundStore {
    private const val PREFS = "driftkey_keyword_sound_prefs"
    private const val KEY_RULES = "keyword_sound_rules"
    const val MAX_RULES = 24
    const val MAX_TRIGGER_LENGTH = 48

    data class Rule(
        val trigger: String,
        val uri: String,
        val label: String = "Custom audio",
        val enabled: Boolean = true
    )

    fun getRules(context: Context): List<Rule> {
        val raw = prefs(context).getString(KEY_RULES, "[]").orEmpty()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val trigger = normalizeTrigger(obj.optString("trigger")) ?: continue
                    val uri = obj.optString("uri").takeIf { it.isNotBlank() } ?: continue
                    add(Rule(trigger, uri, obj.optString("label", "Custom audio"), obj.optBoolean("enabled", true)))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addRule(context: Context, triggerInput: String, uri: String, label: String): Boolean {
        val trigger = normalizeTrigger(triggerInput) ?: return false
        if (uri.isBlank()) return false
        val next = (listOf(Rule(trigger, uri, label.ifBlank { "Custom audio" }, true)) + getRules(context).filterNot {
            it.trigger.equals(trigger, ignoreCase = true)
        }).take(MAX_RULES)
        saveRules(context, next)
        return true
    }

    fun removeRule(context: Context, trigger: String) {
        saveRules(context, getRules(context).filterNot { it.trigger.equals(trigger, ignoreCase = true) })
    }

    fun matchRule(context: Context, beforeCursor: String): Rule? {
        val normalized = normalizeTypedText(beforeCursor)
        if (normalized.isBlank()) return null
        return getRules(context).firstOrNull { rule ->
            rule.enabled && normalized.endsWith(rule.trigger.lowercase()) && hasTriggerBoundary(normalized, rule.trigger)
        }
    }

    private fun hasTriggerBoundary(text: String, trigger: String): Boolean {
        val start = text.length - trigger.length
        return start == 0 || text.getOrNull(start - 1)?.isWhitespace() == true
    }

    private fun normalizeTypedText(text: String): String = text
        .trimEnd()
        .trimEnd { !it.isLetterOrDigit() && !it.isWhitespace() }
        .lowercase()

    private fun normalizeTrigger(input: String): String? = input
        .trim()
        .lowercase()
        .replace(Regex("\\s+"), " ")
        .take(MAX_TRIGGER_LENGTH)
        .takeIf { it.isNotBlank() }

    private fun saveRules(context: Context, rules: List<Rule>) {
        val array = JSONArray()
        rules.take(MAX_RULES).forEach { rule ->
            array.put(JSONObject().apply {
                put("trigger", rule.trigger)
                put("uri", rule.uri)
                put("label", rule.label)
                put("enabled", rule.enabled)
            })
        }
        prefs(context).edit().putString(KEY_RULES, array.toString()).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
