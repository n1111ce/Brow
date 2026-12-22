package com.brow.browser

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Process
import com.brow.browser.data.AdBlockRuleStore
import com.brow.browser.data.BrowDatabase
import com.brow.browser.data.BrowRepository
import com.brow.browser.download.MediaDownloadManager
import com.brow.browser.engine.GeckoEngineManager
import com.brow.browser.safebrowsing.SafeBrowsingManager
import com.brow.browser.update.OtaUpdater
import com.brow.browser.vpn.WarpVpnManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

class BrowApp : Application() {

    val repository: BrowRepository by lazy {
        BrowRepository(BrowDatabase.getInstance(this).savedSiteDao())
    }
    val adBlockRuleStore: AdBlockRuleStore by lazy { AdBlockRuleStore(this) }
    val safeBrowsingManager: SafeBrowsingManager by lazy { SafeBrowsingManager(this) }
    val vpnManager: WarpVpnManager by lazy { WarpVpnManager(this) }
    val downloadManager: MediaDownloadManager by lazy {
        MediaDownloadManager(this) { geckoEngine }
    }
    val otaUpdater: OtaUpdater by lazy { OtaUpdater(this) }
    val geckoEngine: GeckoEngineManager by lazy {
        GeckoEngineManager(
            context = this,
            adBlockRuleStore = adBlockRuleStore,
            isKillSwitchBlocking = { vpnManager.isBlockingTraffic() },
            onBlockedByKillSwitch = { url -> _killSwitchBlockedUrl.tryEmit(url) }
        )
    }

    private val _killSwitchBlockedUrl = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val killSwitchBlockedUrl = _killSwitchBlockedUrl.asSharedFlow()

    override fun onCreate() {
        super.onCreate()
        // CRITICAL: GeckoView spawns child processes (:tab0, :gpu, :socket, etc.)
        // that also invoke Application.onCreate(). Never initialize app singletons
        // or GeckoRuntime inside Gecko child processes!
        if (!isMainProcess()) {
            return
        }

        installCrashLogger()
    }

    private fun isMainProcess(): Boolean {
        val processName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            getProcessName()
        } else {
            val pid = Process.myPid()
            val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            am?.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName
        }
        return processName == null || processName == packageName
    }

    private fun installCrashLogger() {
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val logText = "Thread: ${thread.name}\n$sw"
                getCrashLogFile(this).writeText(logText)
            } catch (_: Throwable) {
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    companion object {
        fun getCrashLogFile(context: Context): File = File(context.filesDir, "last_crash.txt")

        fun readAndClearCrashLog(context: Context): String? {
            val file = getCrashLogFile(context)
            if (!file.exists()) return null
            return try {
                val text = file.readText()
                file.delete()
                text.takeIf { it.isNotBlank() }
            } catch (_: Throwable) {
                null
            }
        }
    }
}
