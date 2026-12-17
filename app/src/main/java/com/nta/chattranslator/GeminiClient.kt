package com.nta.chattranslator

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object GeminiClient {

    data class ApiResult(
        val success: Boolean,
        val text: String
    )

    fun translateForGame(
        apiKey: String,
        modelId: String,
        vietnameseText: String,
        targetLang: String,
        tone: String,
        screenshotJpeg: ByteArray?
    ): ApiResult {
        val systemPrompt = buildTranslateSystemPrompt(targetLang, tone)
        val userPrompt = "Vietnamese message to say in game chat:\n$vietnameseText"
        return callGemini(apiKey, modelId, systemPrompt, userPrompt, screenshotJpeg)
    }

    fun summarizeIncomingChat(
        apiKey: String,
        modelId: String,
        screenshotJpeg: ByteArray?
    ): ApiResult {
        if (screenshotJpeg == null) {
            return ApiResult(false, "Không chụp được màn hình khung chat.")
        }
        val systemPrompt = """
            You are a game chat assistant for the mobile SLG game "Ninety Thousand Acres".
            Look at the screenshot of the in-game chat:
            1. First line: Detect the current mood/tone of the chat in Vietnamese in brackets, e.g. "[Không khí: Đang chửi nhau gắt / Cà khịa / Bàn chiến thuật / Thân thiện / Ngoại giao]".
            2. Next 3-5 short bullet lines: Translate/summarize the latest messages into natural Vietnamese (preserving slang, insults, sarcasm, or SLG terms like rally/tile/reinforce so the player knows exact intent).
            Keep it concise. No extra commentary.
        """.trimIndent()
        val userPrompt = "Nhận diện giọng điệu và dịch nhanh các tin nhắn mới nhất trong ảnh khung chat này sang tiếng Việt."
        return callGemini(apiKey, modelId, systemPrompt, userPrompt, screenshotJpeg)
    }

    private fun buildTranslateSystemPrompt(targetLang: String, tone: String): String {
        val langRule = when (targetLang) {
            "EN" -> "Target language: Natural native gamer English. Use short casual phrases and common SLG abbreviations (omw, ty, mb, np, rally, rein, ez, clown, cry more) where natural. Lowercase is fine."
            "ZH_CN" -> "Target language: Natural Mainland Chinese (Simplified Chinese). Use native SLG gamer slang (大佬, 来了, 谢了, 没事, 支援, 集结, 打地, 菜逼, 急了, 破防了, 滚, 笑死). Never sound like textbook translation. Omit unnecessary trailing periods."
            "ZH_TW" -> "Target language: Natural Taiwanese Mandarin (Traditional Chinese). Use native Taiwan gamer phrasing (大大, 感謝, 馬上到, 沒事, 支援, 集結, 打地, 笑死, 好了啦, 菜雞, 嘴砲, 破防, soft or sharp particles like 喔/啦/屁). Strictly Traditional Chinese characters, no Mainland-only slang."
            else -> "Target language: AUTO-DETECT from the most recent messages in the chat screenshot. Reply in the EXACT same language & script (English, Simplified Chinese for Mainland, or Traditional Chinese for Taiwan) as the people talking. If unclear, default to English."
        }

        val toneRule = when (tone) {
            "TRASHTALK" -> "Tone: Aggressive, sharp native gamer trash-talk / arguing back. Match real SLG world-chat flame energy using authentic native insults/slang (e.g. EN: trash/clown/cry more/stfu; ZH_CN: 菜逼/急了/破防了/别狗叫; ZH_TW: 菜雞/嘴砲/好了啦/別吠) while matching the user's exact Vietnamese meaning. Keep it punchy and realistic for game chat, never polite."
            "BANTER" -> "Tone: Sarcastic, cocky, playful teasing / mocking gamer banter."
            "FRIENDLY" -> "Tone: Friendly, chill alliance teammate."
            "SHORT" -> "Tone: Very short, direct, tactical gamer callout."
            "DIPLOMATIC" -> "Tone: Calm, polite, diplomatic alliance negotiation / peace talk."
            "HYPE" -> "Tone: Hyped, enthusiastic, praising teammates / celebrating a win."
            else -> "Tone: AUTO-DETECT from the chat screenshot AND the user's Vietnamese input. If the chat is arguing/flaming or the user's Vietnamese is aggressive, reply in sharp native gamer trash-talk matching that heat. If friendly/tactical/diplomatic, match that exact vibe seamlessly."
        }

        return """
            You are a native gamer playing the mobile SLG strategy game "Ninety Thousand Acres".
            Use the attached screenshot ONLY to understand the chat context (who is speaking, what topic, alliance/war/rally/resource context, language, and emotional heat).
            Rewrite the user's Vietnamese intent into a short, completely natural in-game chat reply so native players will never suspect it was translated.
            $langRule
            $toneRule
            STRICT OUTPUT RULE: Output ONLY the final chat message ready to paste and send. No quotes, no explanations, no labels, no markdown.
        """.trimIndent()
    }

    private fun callGemini(
        apiKey: String,
        modelId: String,
        systemPrompt: String,
        userPrompt: String,
        screenshotJpeg: ByteArray?
    ): ApiResult {
        if (apiKey.isBlank()) {
            return ApiResult(false, "Chưa nhập Gemini API Key.")
        }

        val endpoint =
            "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$apiKey"
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(endpoint)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = 25000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }

            val parts = JSONArray()
            if (screenshotJpeg != null && screenshotJpeg.isNotEmpty()) {
                val base64Img = Base64.encodeToString(screenshotJpeg, Base64.NO_WRAP)
                val inlineData = JSONObject().apply {
                    put("mime_type", "image/jpeg")
                    put("data", base64Img)
                }
                parts.put(JSONObject().put("inline_data", inlineData))
            }
            parts.put(JSONObject().put("text", userPrompt))

            val body = JSONObject().apply {
                put(
                    "system_instruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", systemPrompt))
                    )
                )
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", parts)
                    )
                )
                put(
                    "generationConfig",
                    JSONObject()
                        .put("temperature", 0.75)
                        .put("maxOutputTokens", 256)
                )
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(body.toString())
                writer.flush()
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = if (stream != null) {
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            } else {
                ""
            }

            if (code !in 200..299) {
                val errMsg = parseErrorMessage(raw, code)
                return ApiResult(false, errMsg)
            }

            val json = JSONObject(raw)
            val candidates = json.optJSONArray("candidates")
            if (candidates == null || candidates.length() == 0) {
                return ApiResult(false, "API không trả về nội dung.")
            }
            val content = candidates.getJSONObject(0).optJSONObject("content")
            val outParts = content?.optJSONArray("parts")
            val sb = StringBuilder()
            if (outParts != null) {
                for (i in 0 until outParts.length()) {
                    val t = outParts.getJSONObject(i).optString("text", "")
                    if (t.isNotEmpty()) sb.append(t)
                }
            }
            val finalText = sb.toString().trim()
            if (finalText.isEmpty()) {
                ApiResult(false, "Kết quả dịch rỗng.")
            } else {
                ApiResult(true, finalText)
            }
        } catch (e: Exception) {
            ApiResult(false, "Lỗi kết nối: ${e.message ?: e.javaClass.simpleName}")
        } finally {
            conn?.disconnect()
        }
    }

    private fun parseErrorMessage(raw: String, code: Int): String {
        return try {
            val obj = JSONObject(raw)
            val msg = obj.optJSONObject("error")?.optString("message")
            if (!msg.isNullOrBlank()) "HTTP $code: $msg" else "HTTP $code"
        } catch (_: Exception) {
            "HTTP $code"
        }
    }
}
