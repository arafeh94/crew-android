package com.arafeh.crew

import android.content.Context
import android.content.Intent
import com.arafeh.crew.ui.Route
import com.arafeh.myapps.sdk.CloudListener

private const val PREFS = "debug"

/** A debug build talks to the made-up PC, unless it was started once with `--es link real` or `joint` (JointLink). */
fun makeLink(context: Context, listener: CloudListener): Link = when (context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("link", "")) {
    "real" -> CloudLink(context, listener)
    "joint" -> JointLink(context, listener)
    else -> FakeLink(context, listener)
}

/**
 * For trying things: adb shell am start -n com.arafeh.crew/.MainActivity --es link real|joint|fake (from the next start), --es pc on|off|fail|late|slow|silent|unsure|nonet|asleep|empty|reset,
 * --es theme dark|light|phone, --es open issue|talk|... --es id SHOP-214 --es more text
 */
fun startsWith(crew: Crew, intent: Intent): Route? {
    intent.getStringExtra("link")?.let { crew.app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("link", it).commit() }
    intent.getStringExtra("key")?.let { JointLink.key(crew.app, it) }
    intent.getStringExtra("theme")?.let(crew::theme)
    intent.getStringExtra("pc")?.let { (crew.link as? FakeLink)?.set(it) }
    return intent.getStringExtra("open")?.let { Route(it, intent.getStringExtra("id").orEmpty(), intent.getStringExtra("more").orEmpty()) }
}
