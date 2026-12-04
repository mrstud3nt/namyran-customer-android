package ir.namyranservice.customer

import android.content.Intent
import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** Reads the published Core manifest; installation and APK signature verification are not implemented here. */
internal data class CustomerRelease(val versionName: String, val code: Int, val mandatory: Boolean, val notes: String)

internal object CustomerReleasePolicy {
    fun allowedUrl(value: String, host: String): Boolean = try {
        val uri = URI(value)
        uri.scheme.equals("https", true) && uri.host.equals(host, true) &&
            uri.userInfo == null && uri.port == -1 && uri.query == null &&
            uri.fragment == null && (uri.path ?: "").endsWith(".apk", ignoreCase = true)
    } catch (_: Exception) { false }

    fun valid(code: Int, current: Int, name: String, sha: String, url: String, host: String): Boolean =
        code > current && name.matches(Regex("[A-Za-z0-9._+\\-]{1,40}")) &&
            sha.matches(Regex("[a-fA-F0-9]{64}")) && allowedUrl(url, host)
}

private suspend fun fetchCustomerRelease(): CustomerRelease? = withContext(Dispatchers.IO) {
    try {
        val endpoint = URL(BuildConfig.API_BASE_URL + "namyran-service/v1/mobile-release/customer?version_code=" + BuildConfig.VERSION_CODE)
        if (!endpoint.protocol.equals("https", true) || !endpoint.host.equals(BuildConfig.API_HOST, true)) return@withContext null
        val connection = endpoint.openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode != 200) return@withContext null
            val bytes = connection.inputStream.use { stream ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (output.size() <= 16384) {
                    val count = stream.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            if (bytes.size > 16384) return@withContext null
            val data = JSONObject(String(bytes, Charsets.UTF_8))
            if (!data.optBoolean("update_available", false)) return@withContext null
            val release = data.optJSONObject("release") ?: return@withContext null
            val name = release.optString("version_name")
            val code = release.optInt("version_code", 0)
            val sha = release.optString("sha256")
            val url = release.optString("download_url")
            if (!CustomerReleasePolicy.valid(code, BuildConfig.VERSION_CODE, name, sha, url, BuildConfig.API_HOST)) return@withContext null
            CustomerRelease(name, code, data.optBoolean("mandatory", false), release.optString("notes").take(1500))
        } finally { connection.disconnect() }
    } catch (_: Exception) { null }
}

@Composable
internal fun CustomerReleaseNotice() {
    val context = LocalContext.current
    var release by remember { mutableStateOf<CustomerRelease?>(null) }
    var dismissed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { release = fetchCustomerRelease() }
    val version = release ?: return
    if (dismissed) return
    AlertDialog(
        onDismissRequest = { dismissed = true },
        title = { Text("نسخه جدید ${version.versionName}") },
        text = { Text((if (version.mandatory) "این نسخه از برنامه دیگر پشتیبانی نمی‌شود.\n" else "") + version.notes + "\\nبرای دریافت نسخه به سایت رسمی مراجعه کنید. بررسی فایل و امضای آن هنوز در برنامه پشتیبانی نمی‌شود.") },
        confirmButton = {
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://" + BuildConfig.API_HOST + "/"))) }
            }) { Text("سایت رسمی") }
        },
        dismissButton = { TextButton(onClick = { dismissed = true }) { Text("بستن") } }
    )
}
