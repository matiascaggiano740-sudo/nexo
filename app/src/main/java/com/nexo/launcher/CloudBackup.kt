package com.nexo.launcher

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Supabase email/password auth and per-user cloud backup. Passwords are never persisted. */
internal class CloudBackupClient(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    data class Session(val accessToken: String, val refreshToken: String, val expiresAt: Long, val userId: String, val email: String)
    fun currentEmail(): String? = readSession()?.email

    suspend fun signUp(email: String, password: String): String = withContext(Dispatchers.IO) {
        val redirect = java.net.URLEncoder.encode(AUTH_CALLBACK, Charsets.UTF_8.name())
        val response = request("/auth/v1/signup?redirect_to=$redirect", "POST",
            JSONObject().put("email", email).put("password", password))
        val access = response.optString("access_token")
        val user = response.optJSONObject("user")
        if (access.isNotBlank() && user != null) {
            saveSession(sessionFrom(response, email))
            "Cuenta creada e iniciada."
        } else "Cuenta creada. Revisá tu correo para confirmar la dirección y después iniciá sesión."
    }

    /** Validate the post-confirmation access token with Supabase without saving it as a login session. */
    suspend fun confirmEmailCallback(uri: android.net.Uri): String = withContext(Dispatchers.IO) {
        val error = uri.getQueryParameter("error_description") ?: uri.getQueryParameter("error")
        require(error.isNullOrBlank()) { error ?: "No se pudo confirmar el correo." }
        val fragment = android.net.Uri.parse("https://callback.invalid/?${uri.fragment.orEmpty()}")
        val type = uri.getQueryParameter("type") ?: fragment.getQueryParameter("type")
        val accessToken = uri.getQueryParameter("access_token") ?: fragment.getQueryParameter("access_token")
        require(type == "signup" && !accessToken.isNullOrBlank()) {
            "El enlace no contiene una confirmación válida. Abrí el enlace más reciente del correo."
        }
        val user = request("/auth/v1/user", "GET", token = accessToken)
        require(!user.optString("email_confirmed_at").isNullOrBlank() || !user.optString("confirmed_at").isNullOrBlank()) {
            "Supabase todavía no confirma esta dirección de correo."
        }
        val email = user.optString("email")
        "Correo${if (email.isNotBlank()) " $email" else ""} confirmado. Ahora iniciá sesión con tu correo y contraseña."
    }

    suspend fun signIn(email: String, password: String) = withContext(Dispatchers.IO) {
        val response = request("/auth/v1/token?grant_type=password", "POST", JSONObject().put("email", email).put("password", password))
        saveSession(sessionFrom(response, email))
    }

    suspend fun saveBackup(json: String) = withContext(Dispatchers.IO) {
        val session = validSession()
        val backup = LauncherBackup.parse(json)
        val body = JSONObject().put("user_id", session.userId).put("backup_version", backup.optInt("version", 1)).put("backup_data", backup)
        request("/rest/v1/launcher_backups?on_conflict=user_id", "POST", body, session.accessToken,
            mapOf("Prefer" to "resolution=merge-duplicates,return=minimal"))
    }

    suspend fun fetchBackup(): String = withContext(Dispatchers.IO) {
        val session = validSession()
        val response = request("/rest/v1/launcher_backups?select=backup_data,updated_at&user_id=eq.${session.userId}&limit=1", "GET", token = session.accessToken)
        val row = response.optJSONArray("rows")?.optJSONObject(0) ?: throw IllegalStateException("Todavía no hay una copia guardada para esta cuenta.")
        val backup = row.optJSONObject("backup_data") ?: throw IllegalStateException("La copia guardada no tiene un formato válido.")
        LauncherBackup.parse(backup.toString()).toString()
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        val session = readSession()
        try { if (session != null) request("/auth/v1/logout", "POST", token = session.accessToken) }
        finally { prefs.edit().clear().apply() }
    }

    private fun sessionFrom(json: JSONObject, fallbackEmail: String): Session {
        val user = json.optJSONObject("user") ?: throw IllegalStateException("La respuesta no incluye la cuenta.")
        val access = json.optString("access_token")
        val refresh = json.optString("refresh_token")
        require(access.isNotBlank() && refresh.isNotBlank()) { "No se recibió una sesión válida." }
        return Session(access, refresh, System.currentTimeMillis() / 1000L + json.optLong("expires_in", 3600L),
            user.optString("id").takeIf(String::isNotBlank) ?: throw IllegalStateException("No se recibió el ID de cuenta."),
            user.optString("email").ifBlank { fallbackEmail })
    }

    private fun validSession(): Session {
        val session = readSession() ?: throw IllegalStateException("Iniciá sesión para usar la copia en la nube.")
        if (session.expiresAt > System.currentTimeMillis() / 1000L + 60L) return session
        val response = request("/auth/v1/token?grant_type=refresh_token", "POST", JSONObject().put("refresh_token", session.refreshToken))
        return sessionFrom(response, session.email).also(::saveSession)
    }

    private fun readSession(): Session? = runCatching {
        val iv = Base64.decode(prefs.getString("iv", null), Base64.NO_WRAP)
        val encrypted = Base64.decode(prefs.getString("session", null), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(128, iv))
        val json = JSONObject(String(cipher.doFinal(encrypted), Charsets.UTF_8))
        Session(json.getString("access"), json.getString("refresh"), json.getLong("expires"), json.getString("user"), json.getString("email"))
    }.getOrNull()

    private fun saveSession(session: Session) {
        val clear = JSONObject().put("access", session.accessToken).put("refresh", session.refreshToken).put("expires", session.expiresAt)
            .put("user", session.userId).put("email", session.email).toString().toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, keystoreKey())
        val encrypted = cipher.doFinal(clear)
        prefs.edit().putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("session", Base64.encodeToString(encrypted, Base64.NO_WRAP)).apply()
    }

    private fun keystoreKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }

    private fun request(path: String, method: String, body: JSONObject? = null, token: String? = null,
        extraHeaders: Map<String, String> = emptyMap()): JSONObject {
        val base = BuildConfig.NEXO_SUPABASE_URL.trimEnd('/')
        require(base.startsWith("https://")) { "La conexión de respaldo debe usar HTTPS." }
        val connection = (URL(base + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method; connectTimeout = 15_000; readTimeout = 20_000
            setRequestProperty("apikey", BuildConfig.NEXO_SUPABASE_PUBLISHABLE_KEY)
            setRequestProperty("Accept", "application/json")
            if (token != null) setRequestProperty("Authorization", "Bearer $token")
            extraHeaders.forEach { (key, value) -> setRequestProperty(key, value) }
            if (body != null) { doOutput = true; setRequestProperty("Content-Type", "application/json; charset=utf-8") }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                val message = runCatching { val error = JSONObject(text); error.optString("msg").ifBlank { error.optString("message") }.ifBlank { error.optString("error_description") } }.getOrNull().orEmpty()
                throw IllegalStateException(message.ifBlank { "No se pudo completar la operación ($status)." })
            }
            return when { text.isBlank() -> JSONObject(); text.trimStart().startsWith("[") -> JSONObject().put("rows", org.json.JSONArray(text)); else -> JSONObject(text) }
        } finally { connection.disconnect() }
    }

    companion object {
        const val AUTH_CALLBACK = "nexo://auth/callback"
        private const val PREFS = "nexo_cloud_backup_session"
        private const val KEY_ALIAS = "nexo_cloud_backup_session_v1"
    }
}
