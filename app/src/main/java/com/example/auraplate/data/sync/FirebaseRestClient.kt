package com.example.auraplate.data.sync

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Client HTTPS nhẹ giao tiếp trực tiếp với Firebase Realtime Database REST API.
 * Không cần file google-services.json hay SDK nặng.
 */
object FirebaseRestClient {

    data class Response(
        val success: Boolean,
        val code: Int,
        val body: String,
        val errorMessage: String = ""
    )

    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val READ_TIMEOUT_MS = 12_000

    fun get(baseUrl: String, path: String, authToken: String = ""): Response =
        request("GET", baseUrl, path, null, authToken)

    fun put(baseUrl: String, path: String, jsonBody: String, authToken: String = ""): Response =
        request("PUT", baseUrl, path, jsonBody, authToken)

    fun patch(baseUrl: String, path: String, jsonBody: String, authToken: String = ""): Response =
        request("PATCH", baseUrl, path, jsonBody, authToken)

    fun delete(baseUrl: String, path: String, authToken: String = ""): Response =
        request("DELETE", baseUrl, path, null, authToken)

    private fun buildEndpoint(baseUrl: String, path: String, authToken: String): String {
        val cleanBase = CloudSyncConfig.normalizeDatabaseUrl(baseUrl)
        val cleanPath = path.trim().trim('/')
        val basePath = if (cleanPath.isEmpty()) "$cleanBase/.json" else "$cleanBase/$cleanPath.json"
        return if (authToken.isNotBlank()) {
            "$basePath?auth=${URLEncoder.encode(authToken, "UTF-8")}"
        } else {
            basePath
        }
    }

    private fun request(
        method: String,
        baseUrl: String,
        path: String,
        body: String?,
        authToken: String
    ): Response {
        var connection: HttpURLConnection? = null
        return try {
            val endpoint = buildEndpoint(baseUrl, path, authToken)
            val url = URL(endpoint)
            connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                useCaches = false
                setRequestProperty("Accept", "application/json")
                if (method == "PATCH") {
                    // Android HttpURLConnection hỗ trợ PATCH tốt hơn qua POST + X-HTTP-Method-Override
                    requestMethod = "POST"
                    setRequestProperty("X-HTTP-Method-Override", "PATCH")
                } else {
                    requestMethod = method
                }
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                }
            }

            if (body != null) {
                OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(body)
                    writer.flush()
                }
            }

            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.use {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText()
            }.orEmpty()

            if (status in 200..299) {
                Response(success = true, code = status, body = text)
            } else {
                Response(
                    success = false,
                    code = status,
                    body = text,
                    errorMessage = friendlyHttpError(status, text)
                )
            }
        } catch (e: Exception) {
            val msg = when {
                e is java.net.UnknownHostException ->
                    "Không tìm thấy máy chủ Firebase. Kiểm tra lại kết nối mạng hoặc đường dẫn URL."
                e is java.net.SocketTimeoutException ->
                    "Hết thời gian kết nối tới Firebase. Vui lòng thử lại."
                else ->
                    "Lỗi kết nối Firebase: ${e.localizedMessage ?: e.javaClass.simpleName}"
            }
            Response(success = false, code = -1, body = "", errorMessage = msg)
        } finally {
            connection?.disconnect()
        }
    }

    private fun friendlyHttpError(status: Int, body: String): String = when (status) {
        401, 403 ->
            "Firebase từ chối quyền truy cập (HTTP $status). Hãy bật quyền .read/.write trong mục Rules của Realtime Database hoặc nhập Auth token."
        404 ->
            "Không tìm thấy cơ sở dữ liệu Firebase (HTTP 404). Hãy kiểm tra lại Database URL."
        else ->
            "Firebase trả lỗi HTTP $status${if (body.isNotBlank()) ": ${body.take(120)}" else ""}"
    }
}
