package com.brow.browser

import android.app.Application
import com.brow.browser.data.BrowDatabase
import com.brow.browser.data.BrowRepository
import com.brow.browser.download.MediaDownloadManager
import com.brow.browser.engine.GeckoEngineManager
import com.brow.browser.update.OtaUpdater
import com.brow.browser.vpn.WarpVpnManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class BrowApp : Application() {

    lateinit var repository: BrowRepository
        private set
    lateinit var vpnManager: WarpVpnManager
        private set
    lateinit var geckoEngine: GeckoEngineManager
        private set
    lateinit var downloadManager: MediaDownloadManager
        private set
    lateinit var otaUpdater: OtaUpdater
        private set

    private val _killSwitchBlockedUrl = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val killSwitchBlockedUrl = _killSwitchBlockedUrl.asSharedFlow()

    override fun onCreate() {
        super.onCreate()
        val db = BrowDatabase.getInstance(this)
        repository = BrowRepository(db.savedSiteDao())
        vpnManager = WarpVpnManager(this)
        downloadManager = MediaDownloadManager(this)
        otaUpdater = OtaUpdater(this)
        geckoEngine = GeckoEngineManager(
            context = this,
            isKillSwitchBlocking = { vpnManager.isBlockingTraffic() },
            onBlockedByKillSwitch = { url -> _killSwitchBlockedUrl.tryEmit(url) }
        )
    }
}
