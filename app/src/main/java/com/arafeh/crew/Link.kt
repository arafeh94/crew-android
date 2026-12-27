package com.arafeh.crew

import android.content.Context
import android.content.Intent
import android.util.Log
import com.arafeh.myapps.sdk.Cloud
import com.arafeh.myapps.sdk.CloudListener
import com.arafeh.myapps.sdk.CloudStatus

/** The way to the PC: My Apps, or the made-up PC of a debug build. */
interface Link {
    val signedIn: Boolean
    val name: String?
    val email: String?
    val status: CloudStatus
    /** Everything is on its way to this phone for the first time. */
    val firstTime: Boolean
    /** The most bytes one item can have now. It changes with the server and My Apps, so ask every time. */
    val maxItem: Int
    val hasStore: Boolean
    val oldStore: Boolean
    var live: Boolean
    fun start()
    fun save(id: String, text: String)
    fun delete(id: String)
    /** Signs in; [ask] opens My Apps' question, whose answer goes to [signedIn]. */
    fun signIn(ask: (Intent) -> Unit)
    fun signedIn(answer: Intent?)
    fun signOut()
    fun openStore(): Intent?
}

/** [door] is only for the joint test of a debug build; null: My Apps on this phone. */
open class CloudLink(context: Context, listener: CloudListener, door: Cloud.Door? = null) : Link {
    private val log = { e: Throwable -> Log.w("Crew", "My Apps: ${e.message}"); Unit }
    protected val cloud = if (door == null) Cloud(context, listener, log = log) else Cloud(context, listener, door = door, log = log)
    override val signedIn get() = cloud.isSignedIn
    override val name get() = cloud.accountName
    override val email get() = cloud.accountEmail
    override val status get() = cloud.status
    override val firstTime get() = cloud.firstTime
    override val maxItem get() = cloud.itemLimit
    override val hasStore get() = cloud.hasMyApps
    override val oldStore get() = cloud.oldMyApps
    override var live by cloud::live
    override fun start() = cloud.start()
    override fun save(id: String, text: String) = cloud.save(id, text)
    override fun delete(id: String) = cloud.delete(id)
    override fun signIn(ask: (Intent) -> Unit) { cloud.signInIntent()?.let(ask) }
    override fun signedIn(answer: Intent?) = cloud.signedIn(answer)
    override fun signOut() = cloud.signOut()
    override fun openStore() = cloud.openMyApps()
}
