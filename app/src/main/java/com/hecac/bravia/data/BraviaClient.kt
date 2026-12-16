package com.hecac.bravia.data

import kotlinx.coroutines.Dispatchers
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

    /** Prueba de conexión: devuelve el modelo (p. ej. KDL-55W950B). */
    suspend fun testConnection(host: String, psk: String): Result<String> =
        rpc(host, psk, "system", "getSystemInformation").mapCatching { body ->
            val root = Json.parseToJsonElement(body).jsonObject
            val result = root["result"]?.jsonArray
                ?: error("Respuesta sin resultado: ${root["error"]}")
            result.first().jsonObject["model"]!!.jsonPrimitive.content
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
