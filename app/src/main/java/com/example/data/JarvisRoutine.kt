package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class RoutineStepType(val id: String, val labelRo: String) {
    MUTE_MEDIA("mute_media", "Pune sunetul media pe mut"),
    VOLUME_UP("volume_up", "Mărește volumul media"),
    FLASHLIGHT_ON("torch_on", "Aprinde lanterna"),
    FLASHLIGHT_OFF("torch_off", "Stinge lanterna"),
    OPEN_WIFI("open_wifi", "Deschide Setări Wi-Fi"),
    OPEN_BLUETOOTH("open_bt", "Deschide Setări Bluetooth"),
    OPEN_DISPLAY("open_display", "Deschide Setări Afișaj"),
    OPEN_BATTERY("open_battery", "Deschide Setări Baterie"),
    SPEAK_TEXT("speak", "Rostește un mesaj vocal"),
    OPEN_APP("open_app", "Deschide o aplicație"),
    RUN_AGENT("run_agent", "Pornește Agent Autonom AI");

    companion object {
        fun fromId(id: String): RoutineStepType? = entries.firstOrNull { it.id == id }
    }
}

data class RoutineStep(
    val type: RoutineStepType,
    val param: String = ""
)

data class JarvisRoutine(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val steps: List<RoutineStep>,
    val isCustom: Boolean = false
)

object RoutineCatalog {
    val starterRoutines: List<JarvisRoutine> = listOf(
        JarvisRoutine(
            id = "rt_focus",
            name = "Mod Concentrare",
            steps = listOf(
                RoutineStep(RoutineStepType.MUTE_MEDIA),
                RoutineStep(RoutineStepType.FLASHLIGHT_OFF),
                RoutineStep(RoutineStepType.SPEAK_TEXT, "Am activat Modul Concentrare. Spor la treabă!")
            )
        ),
        JarvisRoutine(
            id = "rt_night",
            name = "Mod Noapte",
            steps = listOf(
                RoutineStep(RoutineStepType.MUTE_MEDIA),
                RoutineStep(RoutineStepType.FLASHLIGHT_OFF),
                RoutineStep(RoutineStepType.SPEAK_TEXT, "Noapte bună! Am pus sunetul pe mut și am stins lanterna."),
                RoutineStep(RoutineStepType.OPEN_DISPLAY)
            )
        ),
        JarvisRoutine(
            id = "rt_yt_music",
            name = "Muzică YouTube",
            steps = listOf(
                RoutineStep(RoutineStepType.VOLUME_UP),
                RoutineStep(RoutineStepType.RUN_AGENT, "Deschide YouTube și caută muzică de relaxare")
            )
        )
    )

    fun encode(routines: List<JarvisRoutine>): String {
        val arr = JSONArray()
        routines.forEach { r ->
            val stepsArr = JSONArray()
            r.steps.forEach { s ->
                stepsArr.put(JSONObject().apply {
                    put("type", s.type.id)
                    put("param", s.param)
                })
            }
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("name", r.name)
                put("steps", stepsArr)
            })
        }
        return arr.toString()
    }

    fun decode(json: String): List<JarvisRoutine> {
        if (json.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name").trim()
                    if (name.isBlank()) continue
                    val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
                    val stepsArr = obj.optJSONArray("steps") ?: continue
                    val steps = buildList {
                        for (j in 0 until stepsArr.length()) {
                            val so = stepsArr.optJSONObject(j) ?: continue
                            val t = RoutineStepType.fromId(so.optString("type")) ?: continue
                            add(RoutineStep(t, so.optString("param")))
                        }
                    }
                    if (steps.isNotEmpty()) {
                        add(JarvisRoutine(id = id, name = name, steps = steps, isCustom = true))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }
}
