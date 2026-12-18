package com.hecac.bravia.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/** Cliente HTTP para la TV. Un solo OkHttpClient reutilizado (keep-alive). */
class BraviaClient(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(1500, TimeUnit.MILLISECONDS)
        .readTimeout(2000, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(true)
        .build(),
) {
    private val jsonType = "application/json".toMediaType()
    private val xmlType = "text/xml; charset=UTF-8".toMediaType()

    /** JSON-RPC a /sony/<service>. Devuelve el cuerpo crudo. */
    suspend fun rpc(
        host: String, psk: String, service: String, method: String,
        params: String = "[]",
    ): Result<String> = call(
        Request.Builder()
            .url("http://$host/sony/$service")
            .header("X-Auth-PSK", psk)
            .post("""{"method":"$method","params":$params,"id":1,"version":"1.0"}""".toRequestBody(jsonType))
            .build(),
    )

    /** Envía un código IRCC (base64 tal como lo da getRemoteControllerInfo). */
    suspend fun sendIrcc(host: String, psk: String, code: String): Result<String> = call(
        Request.Builder()
            .url("http://$host/sony/IRCC")
            .header("X-Auth-PSK", psk)
            .header("SOAPACTION", "\"urn:schemas-sony-com:service:IRCC:1#X_SendIRCC\"")
            .post(ircc(code).toRequestBody(xmlType))
            .build(),
    )

    data class SystemInfo(val model: String, val mac: String)

    /** Prueba de conexión: modelo (p. ej. KDL-55W950B) y MAC para Wake-on-LAN. */
    suspend fun testConnection(host: String, psk: String): Result<SystemInfo> =
        rpc(host, psk, "system", "getSystemInformation").mapCatching { body ->
            val root = Json.parseToJsonElement(body).jsonObject
            val result = root["result"]?.jsonArray
                ?: error("Respuesta sin resultado: ${root["error"]}")
            val o = result.first().jsonObject
            SystemInfo(o["model"]!!.jsonPrimitive.content, o["macAddr"]!!.jsonPrimitive.content)
        }

    /**
     * Busca la TV entre `hosts` (p. ej. 192.168.1.1..254). Acepta la primera que responda
     * a getSystemInformation con la PSK y, si se conoce, con la misma MAC. Devuelve el host o null.
     */
    suspend fun findTv(hosts: List<String>, psk: String, mac: String?): String? = coroutineScope {
        val fast = http.newBuilder()
            .connectTimeout(500, TimeUnit.MILLISECONDS).readTimeout(900, TimeUnit.MILLISECONDS).build()
        val found = CompletableDeferred<String?>()
        val gate = Semaphore(64)
        val jobs = hosts.map { host ->
            launch(Dispatchers.IO) {
                gate.withPermit {
                    if (probe(fast, host, psk, mac)) found.complete(host)
                }
            }
        }
        launch { jobs.joinAll(); found.complete(null) }
        val result = found.await()
        coroutineContext.cancelChildren()
        result
    }

    private fun probe(fast: OkHttpClient, host: String, psk: String, mac: String?): Boolean = runCatching {
        val req = Request.Builder()
            .url("http://$host/sony/system")
            .header("X-Auth-PSK", psk)
            .post("""{"method":"getSystemInformation","params":[],"id":1,"version":"1.0"}""".toRequestBody(jsonType))
            .build()
        fast.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return@use false
            val o = Json.parseToJsonElement(r.body?.string().orEmpty())
                .jsonObject["result"]!!.jsonArray.first().jsonObject
            mac == null || o["macAddr"]?.jsonPrimitive?.content.equals(mac, ignoreCase = true)
        }
    }.getOrDefault(false)

    /** true si la TV está encendida; false si está en espera o no responde. */
    suspend fun isOn(host: String, psk: String): Boolean =
        rpc(host, psk, "system", "getPowerStatus").getOrNull()?.contains("\"active\"") == true

    /** Wake-on-LAN: paquete mágico UDP al broadcast de la subred y al global. */
    suspend fun wakeOnLan(host: String, mac: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = magicPacket(mac)
            val subnet = host.substringBeforeLast('.') + ".255"
            val targets = listOf(subnet, "255.255.255.255", host.substringBefore(':'))
            java.net.DatagramSocket().use { s ->
                s.broadcast = true
                // Varias rondas y puertos 9 y 7: un solo UDP puede perderse en Wi-Fi.
                repeat(3) {
                    for (addr in targets) for (port in intArrayOf(9, 7)) {
                        s.send(java.net.DatagramPacket(payload, payload.size, java.net.InetAddress.getByName(addr), port))
                    }
                    Thread.sleep(150)
                }
            }
        }
    }

    companion object {
        /** Paquete mágico WoL: 6 x 0xFF + 16 repeticiones de la MAC. */
        fun magicPacket(mac: String): ByteArray {
            val m = mac.split(":", "-").map { it.toInt(16).toByte() }.toByteArray()
            require(m.size == 6) { "MAC inválida" }
            return ByteArray(6) { 0xFF.toByte() } + ByteArray(96) { m[it % 6] }
        }
    }

    private suspend fun call(request: Request): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(request).execute().use { r ->
                val text = r.body?.string().orEmpty()
                if (!r.isSuccessful) error("HTTP ${r.code}") else text
            }
        }
    }

    private fun ircc(code: String) =
        """<?xml version="1.0"?><s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/" s:encodingStyle="http://schemas.xmlsoap.org/soap/encoding/"><s:Body><u:X_SendIRCC xmlns:u="urn:schemas-sony-com:service:IRCC:1"><IRCCCode>$code</IRCCCode></u:X_SendIRCC></s:Body></s:Envelope>"""
}
