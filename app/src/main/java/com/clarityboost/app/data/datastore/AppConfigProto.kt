package com.clarityboost.app.data.datastore

import java.io.InputStream
import java.io.OutputStream
import org.json.JSONObject

data class AppConfigProto(
    val maintenanceMode: Boolean = false,
    val minVersion: String = "1.0.0",
    val latestVersion: String = "1.0.0",
    val maxFileSizeMbFree: Int = 10,
    val maxFileSizeMbPremium: Int = 100,
    val freeDailyCredits: Int = 3
) {
    fun writeTo(output: OutputStream) {
        val json = JSONObject().apply {
            put("maintenance_mode", maintenanceMode)
            put("min_version", minVersion)
            put("latest_version", latestVersion)
            put("max_file_size_mb_free", maxFileSizeMbFree)
            put("max_file_size_mb_premium", maxFileSizeMbPremium)
            put("free_daily_credits", freeDailyCredits)
        }
        output.write(json.toString().toByteArray(Charsets.UTF_8))
    }

    companion object {
        fun getDefaultInstance(): AppConfigProto = AppConfigProto()

        fun parseFrom(input: InputStream): AppConfigProto {
            val jsonString = input.bufferedReader().use { it.readText() }
            if (jsonString.isBlank()) return getDefaultInstance()
            return try {
                val json = JSONObject(jsonString)
                AppConfigProto(
                    maintenanceMode = json.optBoolean("maintenance_mode", false),
                    minVersion = json.optString("min_version", "1.0.0"),
                    latestVersion = json.optString("latest_version", "1.0.0"),
                    maxFileSizeMbFree = json.optInt("max_file_size_mb_free", 10),
                    maxFileSizeMbPremium = json.optInt("max_file_size_mb_premium", 100),
                    freeDailyCredits = json.optInt("free_daily_credits", 3)
                )
            } catch (e: Exception) {
                getDefaultInstance()
            }
        }
    }
}
