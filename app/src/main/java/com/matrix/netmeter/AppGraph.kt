package com.matrix.netmeter

import android.content.Context
import com.matrix.netmeter.data.Preferences
import com.matrix.netmeter.data.UsageRepository
import com.matrix.netmeter.data.apps.AppIconLoader
import com.matrix.netmeter.data.archive.ArchiveDatabase
import com.matrix.netmeter.data.archive.HistoryArchive
import com.matrix.netmeter.data.stats.AndroidNetworkStatsGateway
import com.matrix.netmeter.data.stats.NetworkStatsGateway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Hand-wired dependencies; the app is small enough not to need a DI framework. */
class AppGraph(
    context: Context,
    private val gatewayFactory: (Context) -> NetworkStatsGateway = ::AndroidNetworkStatsGateway,
) {
    private val appContext = context.applicationContext

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val preferences = Preferences(appContext)
    val iconLoader = AppIconLoader(appContext)
    private val database by lazy { ArchiveDatabase.create(appContext) }
    private val archive by lazy { HistoryArchive(database.dao()) }

    val repository: UsageRepository by lazy {
        UsageRepository(appContext, archive, preferences, iconLoader, applicationScope, gatewayFactory)
    }
}
