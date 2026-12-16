package com.matrix.netmeter

import android.app.Application
import com.matrix.netmeter.data.archive.ArchiveWorker

class NetMeterApp : Application() {

    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
        ArchiveWorker.schedule(this, graph.preferences.archiveEnabled)
    }
}
