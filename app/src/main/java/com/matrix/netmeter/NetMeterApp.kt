package com.matrix.netmeter

import android.app.Application
import com.matrix.netmeter.data.archive.ArchiveWorker

open class NetMeterApp : Application() {

    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = createGraph()
        scheduleBackgroundWork()
    }

    /** Overridden by UI tests to supply recorded network history. */
    protected open fun createGraph(): AppGraph = AppGraph(this)

    protected open fun scheduleBackgroundWork() {
        ArchiveWorker.schedule(this, graph.preferences.archiveEnabled)
    }
}
