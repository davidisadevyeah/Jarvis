package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class PrankLineItem(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val text: String,
    val category: String = PrankCatalog.CAT_FUNNY,
    val isCustom: Boolean = false
)

data class PrankVoicePreset(
    val id: String,
    val label: String,
    val rate: Float,
    val pitch: Float
)

object PrankCatalog {
    const val CAT_ALL = "Toate"
    const val CAT_CUSTOM = "Ale mele"
    const val CAT_CALLS = "Apeluri"
    const val CAT_ROBOT = "Robot/AI"
    const val CAT_HOLIDAYS = "Sărbători"
    const val CAT_FUNNY = "Amuzante"

    val filterCategories: List<String> = listOf(
        CAT_ALL,
        CAT_CUSTOM,
        CAT_CALLS,
        CAT_ROBOT,
        CAT_HOLIDAYS,
        CAT_FUNNY
    )

    val editableCategories: List<String> = listOf(
        CAT_CALLS,
        CAT_FUNNY,
        CAT_ROBOT,
        CAT_HOLIDAYS
    )

    val voicePresets: List<PrankVoicePreset> = listOf(
        PrankVoicePreset(id = "normal", label = "Normal", rate = 1.0f, pitch = 1.0f),
        PrankVoicePreset(id = "chipmunk", label = "Veveriță", rate = 1.28f, pitch = 1.55f),
        PrankVoicePreset(id = "giant", label = "Uriaș", rate = 0.84f, pitch = 0.58f),
        PrankVoicePreset(id = "robot_fast", label = "Robot rapid", rate = 1.45f, pitch = 0.94f),
        PrankVoicePreset(id = "sleepy", label = "Somnoros", rate = 0.72f, pitch = 0.82f),
        PrankVoicePreset(id = "official", label = "Anunț oficial", rate = 0.96f, pitch = 0.76f)
    )

    fun presetById(id: String): PrankVoicePreset =
        voicePresets.firstOrNull { it.id == id } ?: voicePresets.first()

    val builtInLines: List<PrankLineItem> = listOf(
        PrankLineItem(
            id = "bi_vacation",
            label = "Vacanță",
            text = "Alo! Ați câștigat o vacanță gratuită… până în bucătărie!",
            category = CAT_CALLS
        ),
        PrankLineItem(
            id = "bi_patience",
            label = "Răbdare 3%",
            text = "Atenție! Nivelul de răbdare a scăzut critic la trei procente.",
            category = CAT_ROBOT
        ),
        PrankLineItem(
            id = "bi_serious",
            label = "Zâmbește",
            text = "Sistemul a detectat o persoană mult prea serioasă. Zâmbiți imediat!",
            category = CAT_ROBOT
        ),
        PrankLineItem(
            id = "bi_santa",
            label = "Moș Crăciun",
            text = "Bună! Te sună Moș Crăciun să verifice dacă ai fost cuminte anul acesta!",
            category = CAT_HOLIDAYS
        ),
        PrankLineItem(
            id = "bi_countdown",
            label = "3-2-1 Farsă",
            text = "Trei, doi, unu… Farsă activată! Nu te panica!",
            category = CAT_FUNNY
        ),
        PrankLineItem(
            id = "bi_pizza",
            label = "Pizza 10",
            text = "Bună ziua, confirmăm comanda dumneavoastră de zece pizza cu ananas. Curierul ajunge în cinci minute!",
            category = CAT_CALLS
        ),
        PrankLineItem(
            id = "bi_courier",
            label = "Curier",
            text = "Alo, sunt la ușă cu un colet uriaș și suspect de ușor. Vă rog să coborâți cu un zâmbet!",
            category = CAT_CALLS
        ),
        PrankLineItem(
            id = "bi_radio",
            label = "Live la radio",
            text = "Felicitări! Tocmai ați intrat în direct la Radio Farsa! Spuneți un banc scurt.",
            category = CAT_CALLS
        ),
        PrankLineItem(
            id = "bi_wifi",
            label = "Semnal Wi-Fi",
            text = "Mesaj automat: semnalul tău de energie a fost înlocuit cu o pauză obligatorie de cafea.",
            category = CAT_ROBOT
        ),
        PrankLineItem(
            id = "bi_battery",
            label = "Baterie glumă",
            text = "Avertisment: telefonul meu are mai multă baterie socială decât tine astăzi!",
            category = CAT_ROBOT
        ),
        PrankLineItem(
            id = "bi_newyear",
            label = "La mulți ani",
            text = "Atenție! Se pregătește petrecerea de Revelion. Aduceți buna dispoziție și cozonacul!",
            category = CAT_HOLIDAYS
        ),
        PrankLineItem(
            id = "bi_elves",
            label = "Spiriduși",
            text = "Aici atelierul de la Polul Nord. Un spiriduș a spus că ai dat deja o farsă azi!",
            category = CAT_HOLIDAYS
        ),
        PrankLineItem(
            id = "bi_sound_test",
            label = "Test voce",
            text = "Test, test, unu, doi, trei. Dacă auzi asta, farsa a funcționat perfect!",
            category = CAT_FUNNY
        ),
        PrankLineItem(
            id = "bi_secret",
            label = "Mesaj secret",
            text = "Acest mesaj se va autodistruge în cinci secunde… Glumeam, doar am vrut să râdem!",
            category = CAT_FUNNY
        ),
        PrankLineItem(
            id = "bi_boss",
            label = "Ședință",
            text = "Ședință de urgență în sufragerie în trei minute. Ordinea de zi: cine face cafeaua!",
            category = CAT_FUNNY
        )
    )

    fun encodeCustomLines(lines: List<PrankLineItem>): String {
        val arr = JSONArray()
        lines.forEach { item ->
            val obj = JSONObject().apply {
                put("id", item.id)
                put("label", item.label)
                put("text", item.text)
                put("category", item.category)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decodeCustomLines(json: String): List<PrankLineItem> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val text = obj.optString("text").trim()
                    if (text.isBlank()) continue
                    val label = obj.optString("label").trim().ifBlank { text.take(18) }
                    val category = obj.optString("category").trim().ifBlank { CAT_FUNNY }
                    val id = obj.optString("id").trim().ifBlank { UUID.randomUUID().toString() }
                    add(
                        PrankLineItem(
                            id = id,
                            label = label,
                            text = text,
                            category = category,
                            isCustom = true
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
