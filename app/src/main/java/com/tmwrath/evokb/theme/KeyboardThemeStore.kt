package com.tmwrath.evokb.theme

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import org.json.JSONObject

/**
 * Local-only theme persistence skeleton.
 *
 * This intentionally stores a JSON shape that is larger than the current UI. Future
 * screens can edit global defaults or individual keys without changing storage.
 */
object KeyboardThemeStore {
    private const val PREFS = "driftkey_theme_prefs"
    private const val KEY_THEME_JSON = "keyboard_theme_json"

    /** Lets UI (e.g., live previews) react to theme changes.
     *  Callers must hold a strong reference to the listener. */
    fun registerChangeListener(context: Context, listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterChangeListener(context: Context, listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(listener)
    }


    fun load(context: Context): KeyboardTheme {
        val json = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_THEME_JSON, null)
            ?: return KeyboardTheme.default()
        return runCatching { parseTheme(JSONObject(json)) }.getOrDefault(KeyboardTheme.default())
    }

    fun save(context: Context, theme: KeyboardTheme) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_JSON, theme.toJson().toString())
            .apply()
    }

    fun reset(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_THEME_JSON)
            .apply()
    }

    fun exportJson(context: Context): JSONObject = load(context).toJson()

    fun importJson(context: Context, obj: JSONObject) {
        save(context, parseTheme(obj))
    }

    fun themeToJson(theme: KeyboardTheme): JSONObject = theme.toJson()

    fun themeFromJson(obj: JSONObject): KeyboardTheme = parseTheme(obj)

    private fun parseTheme(obj: JSONObject): KeyboardTheme {
        val perKey = mutableMapOf<String, KeyStyle>()
        val perKeyObj = obj.optJSONObject("perKeyStyles")
        if (perKeyObj != null) {
            val keys = perKeyObj.keys()
            while (keys.hasNext()) {
                val token = keys.next()
                if (KeyThemeTokens.isRowManagedKeyToken(token)) continue
                val styleObj = perKeyObj.optJSONObject(token) ?: continue
                perKey[token] = parseStyle(styleObj)
            }
        }
        val rawEffect = obj.optString("keyEffect", KeyboardTheme.EFFECT_NONE)
        val defaultTheme = KeyboardTheme.default()
        var parsedGlobalStyle = obj.optJSONObject("globalKeyStyle")?.let(::parseStyle) ?: defaultTheme.globalKeyStyle
        val showBackgrounds = obj.optBoolean("showKeyBackgrounds", false)
        // Migration: before schema v2, both key borders AND key backgrounds were
        // gated behind the background toggle. With backgrounds OFF, neither drew.
        // Now borders draw independently and the key background is driven by the
        // fill color, so a legacy "backgrounds off" theme would suddenly show its
        // previously-invisible borders and key fills. Strip the global fill (most
        // keys inherit it) and all borders once, preserving the floating look.
        // Per-key fills are left alone so bar/row background fills survive; borders
        // set in v2+ themes are kept.
        val isPreV2 = obj.optInt("schemaVersion", 1) < 2
        if (isPreV2 && !showBackgrounds) {
            parsedGlobalStyle = parsedGlobalStyle.copy(
                borderColor = null,
                borderWidthDp = null,
                fillColor = Color.TRANSPARENT
            )
            for (token in perKey.keys.toList()) {
                perKey[token] = perKey.getValue(token).copy(borderColor = null, borderWidthDp = null)
            }
        }
        // The legacy default global text color was an explicit dark; drop it so key
        // text adapts to the keyboard background (and All Key Text Color can set it).
        if (isPreV2 && parsedGlobalStyle.textColor == Color.parseColor("#FF111827")) {
            parsedGlobalStyle = parsedGlobalStyle.copy(textColor = null)
        }
        return KeyboardTheme(
            id = obj.optString("id", KeyboardTheme.DEFAULT_ID),
            displayName = obj.optString("displayName", KeyboardTheme.DEFAULT_NAME),
            enabled = obj.optBoolean("enabled", defaultTheme.enabled),
            keyboardBackgroundColor = parseThemeColorOrNull(obj.optString("keyboardBackgroundColor", ""))?.toOpaqueThemeColor() ?: defaultTheme.keyboardBackgroundColor,
            keyboardVideo = obj.optString("keyboardVideo", "").takeIf { it == "beast" || it.matches(Regex("local:[a-f0-9-]{36}")) },
            keyboardBackgroundImageUri = obj.optString("keyboardBackgroundImageUri", "").takeIf { it.isNotBlank() },
            keyboardBackgroundImageBlur = obj.optInt("keyboardBackgroundImageBlur", defaultTheme.keyboardBackgroundImageBlur).coerceIn(0, 25),
            keyboardBackgroundImageScale = obj.optDouble("keyboardBackgroundImageScale", defaultTheme.keyboardBackgroundImageScale.toDouble()).toFloat().coerceIn(0.5f, 3.0f),
            keyboardBackgroundImageOffsetX = obj.optDouble("keyboardBackgroundImageOffsetX", defaultTheme.keyboardBackgroundImageOffsetX.toDouble()).toFloat().coerceIn(0f, 1f),
            keyboardBackgroundImageOffsetY = obj.optDouble("keyboardBackgroundImageOffsetY", defaultTheme.keyboardBackgroundImageOffsetY.toDouble()).toFloat().coerceIn(0f, 1f),
            keyboardBackgroundOverlayColor = parseThemeColorOrNull(obj.optString("keyboardBackgroundOverlayColor", "")),
            keyboardBackgroundOverlayOpacity = obj.optInt("keyboardBackgroundOverlayOpacity", defaultTheme.keyboardBackgroundOverlayOpacity).coerceIn(0, 100),
            // Adaptive Colors was removed; "Auto" (null fill/text adapting to the
            // keyboard background) replaces it. Force off so legacy adaptive themes
            // render with the normal manual/auto path.
            adaptiveColorsEnabled = false,
            panelRowColor = parseThemeColorOrNull(obj.optString("panelRowColor", "")) ?: defaultTheme.panelRowColor,
            keyHintColor = parseThemeColorOrNull(obj.optString("keyHintColor", "")) ?: defaultTheme.keyHintColor,
            cursorLensColor = parseThemeColorOrNull(obj.optString("cursorLensColor", "")),
            showKeyBackgrounds = showBackgrounds,
            breathingSpeed = obj.optInt("breathingSpeed", 5).coerceIn(1, 10),
            keyEffect = when (rawEffect) {
                KeyboardTheme.EFFECT_BREATHING -> KeyboardTheme.EFFECT_BREATHING
                KeyboardTheme.EFFECT_BLOOD_KEYS, KeyboardTheme.EFFECT_HORROR_KEYS -> KeyboardTheme.EFFECT_BLOOD_KEYS
                KeyboardTheme.EFFECT_ARES_KEYS -> KeyboardTheme.EFFECT_ARES_KEYS
                KeyboardTheme.EFFECT_SIGNAL_LOSS_KEYS -> KeyboardTheme.EFFECT_SIGNAL_LOSS_KEYS
                KeyboardTheme.EFFECT_ENCRYPTED_KEYS -> KeyboardTheme.EFFECT_ENCRYPTED_KEYS
                KeyboardTheme.EFFECT_RGB_KEYS -> KeyboardTheme.EFFECT_RGB_KEYS
                KeyboardTheme.EFFECT_LIVING_KEYS -> KeyboardTheme.EFFECT_LIVING_KEYS
                KeyboardTheme.EFFECT_PENUMBRA_KEYS -> KeyboardTheme.EFFECT_PENUMBRA_KEYS
                else -> KeyboardTheme.EFFECT_NONE
            },
            globalKeyStyle = parsedGlobalStyle,
            perKeyStyles = perKey,
            panelAnimations = buildMap {
                val modes = obj.optJSONObject("panelAnimations") ?: return@buildMap
                for (key in modes.keys()) {
                    if (key != "global" && ThemeSection.values().none { it.panel && it.token == key }) continue
                    val mode = modes.optString(key)
                    if (com.tmwrath.evokb.keyboard.PanelAnimation.values().any { it.name == mode }) put(key,mode)
                }
            },
            // Absent in legacy payloads -> EffectColors.NONE, so old themes render with built-in
            // effect colors, unchanged. Slots are packed-ARGB ints (no hex/Color parsing needed).
            effectColors = EffectColors.fromJson(obj.optJSONObject("effectColors"))
        )
    }

    private fun parseStyle(obj: JSONObject): KeyStyle = KeyStyle(
        fillColor = parseThemeColorOrNull(obj.optString("fillColor", "")),
        pressedFillColor = parseThemeColorOrNull(obj.optString("pressedFillColor", "")),
        textColor = parseThemeColorOrNull(obj.optString("textColor", "")),
        borderColor = parseThemeColorOrNull(obj.optString("borderColor", "")),
        borderWidthDp = obj.optDoubleOrNull("borderWidthDp")?.toFloat(),
        keyBackgroundVisible = obj.optBooleanOrNull("keyBackgroundVisible"),
        fontSizeSp = obj.optDoubleOrNull("fontSizeSp")?.toFloat(),
        fontFamily = obj.optStringOrNull("fontFamily"),
        fontStyle = obj.optIntOrNull("fontStyle")?.coerceIn(Typeface.NORMAL, Typeface.BOLD_ITALIC),
        letterSpacingEm = obj.optDoubleOrNull("letterSpacingEm")?.toFloat()
    )

    private fun KeyboardTheme.toJson(): JSONObject = JSONObject().apply {
        put("schemaVersion", 2)
        put("id", id)
        put("displayName", displayName)
        put("enabled", enabled)
        keyboardBackgroundColor?.let { put("keyboardBackgroundColor", it.toOpaqueThemeColor().toThemeColorString()) }
        keyboardVideo?.let { put("keyboardVideo", it) }
        keyboardBackgroundImageUri?.takeIf { it.isNotBlank() }?.let { put("keyboardBackgroundImageUri", it) }
        put("keyboardBackgroundImageBlur", keyboardBackgroundImageBlur)
        put("keyboardBackgroundImageScale", keyboardBackgroundImageScale.toDouble())
        put("keyboardBackgroundImageOffsetX", keyboardBackgroundImageOffsetX.toDouble())
        put("keyboardBackgroundImageOffsetY", keyboardBackgroundImageOffsetY.toDouble())
        keyboardBackgroundOverlayColor?.let { put("keyboardBackgroundOverlayColor", it.toThemeColorString()) }
        put("keyboardBackgroundOverlayOpacity", keyboardBackgroundOverlayOpacity)
        put("adaptiveColorsEnabled", adaptiveColorsEnabled)
        panelRowColor?.let { put("panelRowColor", it.toThemeColorString()) }
        keyHintColor?.let { put("keyHintColor", it.toThemeColorString()) }
        cursorLensColor?.let { put("cursorLensColor", it.toThemeColorString()) }
        put("showKeyBackgrounds", showKeyBackgrounds)
        put("keyEffect", keyEffect)
        put("breathingSpeed", breathingSpeed.coerceIn(1, 10))
        // Only written when at least one slot is customized, so default themes gain no extra bytes.
        if (!effectColors.isEmpty) put("effectColors", effectColors.toJson())
        put("globalKeyStyle", globalKeyStyle.toJson())
        put("panelAnimations", JSONObject(panelAnimations))
        put("perKeyStyles", JSONObject().apply {
            for ((token, style) in perKeyStyles) put(token, style.toJson())
        })
    }

    private fun KeyStyle.toJson(): JSONObject = JSONObject().apply {
        fillColor?.let { put("fillColor", it.toThemeColorString()) }
        pressedFillColor?.let { put("pressedFillColor", it.toThemeColorString()) }
        textColor?.let { put("textColor", it.toThemeColorString()) }
        borderColor?.let { put("borderColor", it.toThemeColorString()) }
        borderWidthDp?.let { put("borderWidthDp", it.toDouble()) }
        keyBackgroundVisible?.let { put("keyBackgroundVisible", it) }
        fontSizeSp?.let { put("fontSizeSp", it.toDouble()) }
        fontFamily?.takeIf { it.isNotBlank() }?.let { put("fontFamily", it) }
        fontStyle?.let { put("fontStyle", it) }
        letterSpacingEm?.let { put("letterSpacingEm", it.toDouble()) }
    }

    private fun JSONObject.optDoubleOrNull(name: String): Double? = if (has(name) && !isNull(name)) optDouble(name) else null
    private fun JSONObject.optIntOrNull(name: String): Int? = if (has(name) && !isNull(name)) optInt(name) else null
    private fun JSONObject.optBooleanOrNull(name: String): Boolean? = if (has(name) && !isNull(name)) optBoolean(name) else null
    private fun JSONObject.optStringOrNull(name: String): String? = optString(name, "").takeIf { it.isNotBlank() }
}
