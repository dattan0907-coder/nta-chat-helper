package com.nta.chattranslator

import android.content.Context

object Prefs {
    private const val FILE_NAME = "nta_chat_prefs"
    private const val KEY_API_KEY = "api_key"
    private const val KEY_MODEL_ID = "model_id"
    private const val KEY_LANG = "target_lang"
    private const val KEY_TONE = "tone"

    const val DEFAULT_MODEL = "gemini-2.5-flash"

    val LANGUAGES = listOf("AUTO", "EN", "ZH_CN", "ZH_TW")
    val LANGUAGE_LABELS = listOf(
        "AUTO (Tự khớp ngôn ngữ khung chat)",
        "EN (Tiếng Anh - Gamer)",
        "ZH_CN (Trung Giản thể - Đại lục)",
        "ZH_TW (Đài Loan Phồn thể)"
    )

    val TONES = listOf("FRIENDLY", "SHORT", "BANTER")
    val TONE_LABELS = listOf(
        "Thân thiện / Đồng minh",
        "Ngắn gọn / Chiến thuật",
        "Cà khịa nhẹ / Vui vẻ"
    )

    private fun prefs(context: Context) =
        context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    fun getApiKey(context: Context): String =
        prefs(context).getString(KEY_API_KEY, "")?.trim().orEmpty()

    fun setApiKey(context: Context, key: String) {
        prefs(context).edit().putString(KEY_API_KEY, key.trim()).apply()
    }

    fun getModelId(context: Context): String {
        val v = prefs(context).getString(KEY_MODEL_ID, DEFAULT_MODEL)?.trim().orEmpty()
        return if (v.isEmpty()) DEFAULT_MODEL else v
    }

    fun setModelId(context: Context, modelId: String) {
        val clean = modelId.trim().ifEmpty { DEFAULT_MODEL }
        prefs(context).edit().putString(KEY_MODEL_ID, clean).apply()
    }

    fun getLang(context: Context): String =
        prefs(context).getString(KEY_LANG, "AUTO") ?: "AUTO"

    fun setLang(context: Context, lang: String) {
        prefs(context).edit().putString(KEY_LANG, lang).apply()
    }

    fun getTone(context: Context): String =
        prefs(context).getString(KEY_TONE, "FRIENDLY") ?: "FRIENDLY"

    fun setTone(context: Context, tone: String) {
        prefs(context).edit().putString(KEY_TONE, tone).apply()
    }
}
