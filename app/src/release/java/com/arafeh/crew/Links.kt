package com.arafeh.crew

import android.content.Context
import android.content.Intent
import com.arafeh.crew.ui.Route
import com.arafeh.myapps.sdk.CloudListener

fun makeLink(context: Context, listener: CloudListener): Link = CloudLink(context, listener)

@Suppress("UNUSED_PARAMETER") fun startsWith(crew: Crew, intent: Intent): Route? = null
