package com.matrix.netmeter.data.apps

/** What a usage record belongs to. */
enum class AppKind {
    /** One installed (or retained-but-uninstalled) package with its own UID. */
    APP,

    /** Several packages that share one UID; Android cannot split traffic between them. */
    SHARED_UID,

    /** Core OS UIDs below 10000 (root, system, media, ...), folded like Android Settings does. */
    ANDROID_OS,

    /** Android's combined record for every app that was uninstalled (UID_REMOVED). */
    REMOVED_APPS,

    /** Devices using this phone's hotspot / tethering (UID_TETHERING). */
    TETHERING,

    /** The Android 13+ SDK Runtime sandbox of an app. */
    SDK_SANDBOX,

    /** Isolated processes (UIDs 90000-99999); Android does not record which app started them. */
    ISOLATED_PROCESS,

    /** A UID that no installed or known package owns. */
    UNKNOWN_UID,
}

enum class InstallStatus {
    INSTALLED,

    /** Uninstalled, but Android kept the package entry (e.g. data kept, or installed for another user only). */
    UNINSTALLED_RETAINED,

    /** Uninstalled; identified from NetMeter's own on-device history recorded while it was installed. */
    UNINSTALLED_RECORDED,

    /** Not an app (OS, tethering, removed-apps aggregate, unknown UID). */
    NOT_APPLICABLE,
}

enum class AppSection { INSTALLED, UNINSTALLED, UNIDENTIFIED }

/**
 * A resolved owner of network usage.
 *
 * @property key stable identity used to merge live and archived records: "pkg:<name>",
 *   "shared:<sharedUserId>", "special:<name>" or "uid:<uid>".
 * @property iconPackage installed package whose icon can be shown, if any.
 * @property lastKnownOwner for unknown UIDs: the app NetMeter last saw holding this UID.
 *   Shown as a hint only; the usage is never attributed to it.
 */
data class AppIdentity(
    val key: String,
    val kind: AppKind,
    val status: InstallStatus,
    val label: String,
    val packages: List<String>,
    val isSystem: Boolean,
    val iconPackage: String?,
    val uid: Int?,
    val lastKnownOwner: String? = null,
    val lastSeenMillis: Long? = null,
) {
    val section: AppSection
        get() = when (kind) {
            AppKind.REMOVED_APPS -> AppSection.UNINSTALLED
            AppKind.UNKNOWN_UID, AppKind.ISOLATED_PROCESS -> AppSection.UNIDENTIFIED
            AppKind.APP, AppKind.SHARED_UID, AppKind.SDK_SANDBOX -> when (status) {
                InstallStatus.UNINSTALLED_RETAINED, InstallStatus.UNINSTALLED_RECORDED -> AppSection.UNINSTALLED
                else -> AppSection.INSTALLED
            }
            AppKind.ANDROID_OS, AppKind.TETHERING -> AppSection.INSTALLED
        }

    /**
     * Whether Android keeps a foreground/background split for this record. Android merges an
     * uninstalled app's history into UID_REMOVED as background traffic, and records tethering
     * without an app state, so a split would be misleading for those.
     */
    val stateSplitMeaningful: Boolean
        get() = kind != AppKind.REMOVED_APPS && kind != AppKind.TETHERING

    companion object {
        const val KEY_ANDROID_OS = "special:android_os"
        const val KEY_REMOVED = "special:removed"
        const val KEY_TETHERING = "special:tethering"

        fun packageKey(packageName: String) = "pkg:$packageName"
        fun sharedKey(sharedUserId: String) = "shared:$sharedUserId"
        fun uidKey(uid: Int) = "uid:$uid"
    }
}
