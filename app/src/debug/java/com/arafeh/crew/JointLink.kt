package com.arafeh.crew

import android.content.Context
import android.content.Intent
import com.arafeh.myapps.sdk.Cloud
import com.arafeh.myapps.sdk.CloudListener
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * For the joint test with Crew on the PC, in debug builds only: the real SDK, but its questions go to an accounts server on the computer
 * that runs this emulator (10.0.2.2) instead of to My Apps, with a key the test made (`--es link joint --es key ...`).
 */
class JointLink(context: Context, listener: CloudListener) : CloudLink(context, listener, Door(context)) {
    override val hasStore get() = true
    override val oldStore get() = false
    /** What My Apps' question would have answered. */
    override fun signIn(ask: (Intent) -> Unit) = cloud.signedIn(Intent().putExtra("name", "Sara Lee").putExtra("email", "sara@example.com"))

    private class Door(private val app: Context) : Cloud.Door {
        override fun ask(what: String, body: String?): Cloud.Answer {
            val (method, path) = what.split(' ', limit = 2); val c = URL(SERVER + path).openConnection() as HttpURLConnection
            try {
                c.requestMethod = method; c.connectTimeout = 5000; c.readTimeout = if (path == "/v1/listen") 0 else 30_000
                c.setRequestProperty("Authorization", "Bearer ${key(app)}")
                if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(body.toByteArray()) } }
                val status = c.responseCode
                return Cloud.Answer(status, c.date, (if (status < 400) c.inputStream else c.errorStream) ?: ByteArrayInputStream(ByteArray(0)), 25_000_000)
            } catch (e: IOException) { return Cloud.Answer(0, 0, ByteArrayInputStream(ByteArray(0))) }
        }
    }

    companion object {
        private const val SERVER = "http://10.0.2.2:7451"
        private fun prefs(app: Context) = app.getSharedPreferences("debug", Context.MODE_PRIVATE)
        private fun key(app: Context) = prefs(app).getString("key", "")
        fun key(app: Context, new: String) { prefs(app).edit().putString("key", new).commit() }
    }
}
