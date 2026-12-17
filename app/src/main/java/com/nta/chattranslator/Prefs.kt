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

    val TONES = listOf(
        "AUTO",
        "TRASHTALK",
        "BANTER",
        "FRIENDLY",
        "SHORT",
        "DIPLOMATIC",
        "HYPE"
    )

    val TONE_SHORT_LABELS = mapOf(
        "AUTO" to "Vibe:AUTO",
        "TRASHTALK" to "Chửi gắt",
        "BANTER" to "Cà khịa",
        "FRIENDLY" to "Thân thiện",
        "SHORT" to "Ngắn gọn",
        "DIPLOMATIC" to "Ngoại giao",
        "HYPE" to "Cổ vũ"
    )

    val TONE_LABELS = listOf(
        "AUTO (Tự nhận diện giọng điệu theo đoạn chat)",
        "Chửi nhau / Gắt / Toxic bản địa",
        "Cà khịa / Khiêu khích / Mỉa mai",
        "Thân thiện / Đồng minh",
        "Ngắn gọn / Call chiến thuật",
        "Ngoại giao / Lịch sự / Thương lượng",
        "Hào hứng / Khen ngợi / Cổ vũ"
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
        prefs(context).getString(KEY_TONE, "AUTO") ?: "AUTO"

    fun setTone(context: Context, tone: String) {
        prefs(context).edit().putString(KEY_TONE, tone).apply()
    }

    fun getToneShortLabel(tone: String): String =
        TONE_SHORT_LABELS[tone] ?: "Vibe:AUTO"
}
