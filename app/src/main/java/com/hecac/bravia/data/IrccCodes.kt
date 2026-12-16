package com.hecac.bravia.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Códigos IRCC leídos de la propia TV (getRemoteControllerInfo) y cacheados. */
class IrccCodes(private val client: BraviaClient, private val store: TvSettingsStore) {
    private var codes: Map<String, String> = emptyMap()

    suspend fun codeFor(name: String, host: String, psk: String): String? {
        if (codes.isEmpty()) codes = loadCache() ?: fetch(host, psk) ?: return null
        return codes[name]
    }

    fun invalidate() { codes = emptyMap() }

    private suspend fun loadCache(): Map<String, String>? =
        store.irccCache()?.let { parseMap(it) }?.takeIf { it.isNotEmpty() }

    private suspend fun fetch(host: String, psk: String): Map<String, String>? {
        val body = client.rpc(host, psk, "system", "getRemoteControllerInfo").getOrNull() ?: return null
        val list = runCatching {
            Json.parseToJsonElement(body).jsonObject["result"]!!.jsonArray[1].jsonArray
        }.getOrNull() ?: return null
        val map = list.associate {
            val o = it.jsonObject
            o["name"]!!.jsonPrimitive.content to o["value"]!!.jsonPrimitive.content
        }
        val json = buildJsonObject { map.forEach { (k, v) -> put(k, v) } }.toString()
        store.saveIrccCache(json)
        return map
    }

    private fun parseMap(json: String): Map<String, String>? = runCatching {
        (Json.parseToJsonElement(json) as JsonObject).mapValues { it.value.jsonPrimitive.content }
    }.getOrNull()
}
