package com.matrix.netmeter.data.apps

import android.Manifest
import android.app.usage.NetworkStats
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import com.matrix.netmeter.R
import com.matrix.netmeter.data.dataset.ArchivedIdentity

/**
 * Maps Android UIDs (and keys saved in NetMeter's archive) to app identities, using a snapshot
 * of the package list taken when the resolver is created. Create one per data load.
 *
 * It never guesses: a UID that no package owns stays an unknown UID, even if NetMeter knows
 * which app held it earlier (that is only offered as a hint).
 */
class AppResolver(
    private val context: Context,
    archivedIdentities: Map<String, ArchivedIdentity> = emptyMap(),
) {
    private val pm: PackageManager = context.packageManager
    private val myUserId = Process.myUid() / PER_USER_RANGE
    private val uidCache = HashMap<Int, AppIdentity>()

    /** Last app NetMeter saw holding each UID (from the archive), for unknown-UID hints. */
    private val lastOwnerByUid: Map<Int, ArchivedIdentity> = archivedIdentities.values
        .filter { it.appKey.startsWith("pkg:") || it.appKey.startsWith("shared:") }
        .groupBy { it.lastUid }
        .mapValues { (_, list) -> list.maxBy { it.lastSeenMillis } }

    /** Every package Android still has an entry for, including uninstalled-but-retained ones. */
    private val allApplications: List<ApplicationInfo> by lazy {
        runCatching { installedApplications(PackageManager.MATCH_UNINSTALLED_PACKAGES) }.getOrDefault(emptyList())
    }

    private val retainedByUid: Map<Int, List<ApplicationInfo>> by lazy {
        allApplications.filter { !it.isInstalledForUser() }.groupBy { it.uid }
    }

    private val applicationByPackage: Map<String, ApplicationInfo> by lazy {
        allApplications.associateBy { it.packageName }
    }

    fun resolveUid(uid: Int): AppIdentity = uidCache.getOrPut(uid) { computeUid(uid) }

    fun resolveArchivedKey(key: String, archived: ArchivedIdentity?): AppIdentity {
        when {
            key == AppIdentity.KEY_ANDROID_OS -> return androidOs()
            key == AppIdentity.KEY_REMOVED -> return removedApps()
            key == AppIdentity.KEY_TETHERING -> return tethering()
            key.startsWith(SDK_PREFIX) -> {
                val parent = resolveArchivedKey(key.removePrefix(SDK_PREFIX), null)
                return sdkSandbox(parent, archived?.lastUid ?: parent.uid ?: -1)
            }
            key.startsWith("uid:") -> {
                val uid = key.removePrefix("uid:").toIntOrNull() ?: -1
                return unknownUid(uid, archived?.lastSeenMillis)
            }
        }
        // An app or shared UID: prefer what is on the device now.
        val packages = archived?.packages?.ifEmpty { null }
            ?: listOfNotNull(key.removePrefix("pkg:").takeIf { key.startsWith("pkg:") })
        for (packageName in packages) {
            val info = applicationByPackage[packageName] ?: continue
            val current = resolveUid(info.uid)
            if (current.kind == AppKind.APP || current.kind == AppKind.SHARED_UID) {
                if (key == current.key || packageName in current.packages) return current
            }
        }
        return AppIdentity(
            key = key,
            kind = if (key.startsWith("shared:")) AppKind.SHARED_UID else AppKind.APP,
            status = InstallStatus.UNINSTALLED_RECORDED,
            label = archived?.label ?: packages.firstOrNull() ?: key,
            packages = packages,
            isSystem = archived?.isSystem ?: false,
            iconPackage = null,
            uid = archived?.lastUid,
            lastSeenMillis = archived?.lastSeenMillis,
        )
    }

    /** Readable name of a UID folded into Android OS, e.g. "1000 · system". */
    fun osUidLabel(uid: Int): String {
        val name = when (uid) {
            0 -> "root"
            else -> runCatching { pm.getNameForUid(uid) }.getOrNull()?.substringBefore(':')
        }
        return if (name.isNullOrBlank()) uid.toString() else "$uid · $name"
    }

    /**
     * Installed apps that can use the network (request INTERNET) but have no records at all;
     * listed only when the user asks to include apps without usage.
     */
    fun installedNetworkApps(): List<AppIdentity> {
        val packages: List<PackageInfo> = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
            }
        }.getOrDefault(emptyList())
        return packages
            .filter { info -> info.requestedPermissions?.contains(Manifest.permission.INTERNET) == true }
            .mapNotNull { info -> info.applicationInfo?.uid }
            .distinct()
            .map(::resolveUid)
            .filter { it.status == InstallStatus.INSTALLED && (it.kind == AppKind.APP || it.kind == AppKind.SHARED_UID) }
            .distinctBy { it.key }
    }

    // ---------------------------------------------------------------------------------------

    private fun computeUid(uid: Int): AppIdentity {
        when (uid) {
            NetworkStats.Bucket.UID_REMOVED -> return removedApps()
            NetworkStats.Bucket.UID_TETHERING -> return tethering()
        }
        if (uid < 0) return unknownUid(uid, null)
        if (uid / PER_USER_RANGE != myUserId) return unknownUid(uid, null)
        val appId = uid % PER_USER_RANGE
        return when {
            appId < FIRST_APPLICATION_UID -> androidOs()
            appId <= LAST_APPLICATION_UID -> resolveAppUid(uid)
            appId in FIRST_SDK_SANDBOX_UID..LAST_SDK_SANDBOX_UID -> {
                val parentUid = uid - (FIRST_SDK_SANDBOX_UID - FIRST_APPLICATION_UID)
                sdkSandbox(resolveUid(parentUid), uid)
            }
            appId in FIRST_ISOLATED_RANGE_UID..LAST_ISOLATED_UID -> AppIdentity(
                key = AppIdentity.uidKey(uid),
                kind = AppKind.ISOLATED_PROCESS,
                status = InstallStatus.NOT_APPLICABLE,
                label = context.getString(R.string.label_isolated_process, uid),
                packages = emptyList(),
                isSystem = false,
                iconPackage = null,
                uid = uid,
            )
            else -> unknownUid(uid, null)
        }
    }

    private fun resolveAppUid(uid: Int): AppIdentity {
        val installed = runCatching { pm.getPackagesForUid(uid) }.getOrNull()
            ?.filterNotNull()?.sorted().orEmpty()
        if (installed.isNotEmpty()) return identityForPackages(uid, installed, InstallStatus.INSTALLED)
        val retained = retainedByUid[uid]?.map { it.packageName }?.sorted().orEmpty()
        if (retained.isNotEmpty()) return identityForPackages(uid, retained, InstallStatus.UNINSTALLED_RETAINED)
        return unknownUid(uid, null)
    }

    private fun identityForPackages(uid: Int, packages: List<String>, status: InstallStatus): AppIdentity {
        val infos = packages.mapNotNull { applicationByPackage[it] ?: applicationInfo(it) }
        val isSystem = infos.isNotEmpty() && infos.all { it.isSystemApp() }
        if (packages.size == 1) {
            val packageName = packages.single()
            val info = infos.firstOrNull()
            return AppIdentity(
                key = AppIdentity.packageKey(packageName),
                kind = AppKind.APP,
                status = status,
                label = info?.let(::loadLabel) ?: packageName,
                packages = packages,
                isSystem = isSystem,
                iconPackage = packageName,
                uid = uid,
            )
        }
        val sharedUserId = packages.firstNotNullOfOrNull { sharedUserIdOf(it) }
            ?: runCatching { pm.getNameForUid(uid) }.getOrNull()?.substringBefore(':')
            ?: packages.joinToString(",")
        val sharedLabel = packages.firstNotNullOfOrNull { sharedUserLabelOf(it) }
        val memberLabels = infos.map(::loadLabel).sorted()
        val label = sharedLabel ?: run {
            val first = memberLabels.firstOrNull() ?: packages.first()
            context.resources.getQuantityString(R.plurals.label_shared_uid, packages.size - 1, first, packages.size - 1)
        }
        val iconPackage = infos.firstOrNull { !it.isSystemApp() }?.packageName ?: packages.first()
        return AppIdentity(
            key = AppIdentity.sharedKey(sharedUserId),
            kind = AppKind.SHARED_UID,
            status = status,
            label = label,
            packages = packages,
            isSystem = isSystem,
            iconPackage = iconPackage,
            uid = uid,
        )
    }

    private fun sdkSandbox(parent: AppIdentity, uid: Int): AppIdentity {
        if (parent.kind != AppKind.APP && parent.kind != AppKind.SHARED_UID) return unknownUid(uid, null)
        return AppIdentity(
            key = SDK_PREFIX + parent.key,
            kind = AppKind.SDK_SANDBOX,
            status = parent.status,
            label = context.getString(R.string.label_sdk_runtime, parent.label),
            packages = parent.packages,
            isSystem = parent.isSystem,
            iconPackage = parent.iconPackage,
            uid = uid,
        )
    }

    private fun unknownUid(uid: Int, lastSeen: Long?): AppIdentity {
        val owner = lastOwnerByUid[uid]
        return AppIdentity(
            key = AppIdentity.uidKey(uid),
            kind = AppKind.UNKNOWN_UID,
            status = InstallStatus.NOT_APPLICABLE,
            label = context.getString(R.string.label_unknown_uid, uid),
            packages = emptyList(),
            isSystem = false,
            iconPackage = null,
            uid = uid,
            lastKnownOwner = owner?.label,
            lastSeenMillis = owner?.lastSeenMillis ?: lastSeen,
        )
    }

    private fun androidOs() = AppIdentity(
        key = AppIdentity.KEY_ANDROID_OS,
        kind = AppKind.ANDROID_OS,
        status = InstallStatus.NOT_APPLICABLE,
        label = context.getString(R.string.label_android_os),
        packages = emptyList(),
        isSystem = true,
        iconPackage = null,
        uid = Process.SYSTEM_UID,
    )

    private fun removedApps() = AppIdentity(
        key = AppIdentity.KEY_REMOVED,
        kind = AppKind.REMOVED_APPS,
        status = InstallStatus.NOT_APPLICABLE,
        label = context.getString(R.string.label_removed_apps),
        packages = emptyList(),
        isSystem = false,
        iconPackage = null,
        uid = NetworkStats.Bucket.UID_REMOVED,
    )

    private fun tethering() = AppIdentity(
        key = AppIdentity.KEY_TETHERING,
        kind = AppKind.TETHERING,
        status = InstallStatus.NOT_APPLICABLE,
        label = context.getString(R.string.label_tethering),
        packages = emptyList(),
        isSystem = false,
        iconPackage = null,
        uid = NetworkStats.Bucket.UID_TETHERING,
    )

    private fun installedApplications(flags: Int): List<ApplicationInfo> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledApplications(flags)
        }

    private fun applicationInfo(packageName: String): ApplicationInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(PackageManager.MATCH_UNINSTALLED_PACKAGES.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(packageName, PackageManager.MATCH_UNINSTALLED_PACKAGES)
        }
    }.getOrNull()

    private fun packageInfo(packageName: String): PackageInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(PackageManager.MATCH_UNINSTALLED_PACKAGES.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, PackageManager.MATCH_UNINSTALLED_PACKAGES)
        }
    }.getOrNull()

    @Suppress("DEPRECATION") // sharedUserId is deprecated for new apps but still reported for existing ones.
    private fun sharedUserIdOf(packageName: String): String? = packageInfo(packageName)?.sharedUserId

    /** The label Android Settings shows for a shared UID, if its packages define one. */
    private fun sharedUserLabelOf(packageName: String): String? {
        val info = packageInfo(packageName) ?: return null
        val resId = info.sharedUserLabel
        if (resId == 0) return null
        val appInfo = info.applicationInfo ?: return null
        return runCatching { pm.getText(packageName, resId, appInfo)?.toString() }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun loadLabel(info: ApplicationInfo): String =
        runCatching { info.loadLabel(pm).toString() }.getOrNull()?.takeIf { it.isNotBlank() } ?: info.packageName

    private fun ApplicationInfo.isSystemApp(): Boolean =
        (flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0

    private fun ApplicationInfo.isInstalledForUser(): Boolean = (flags and ApplicationInfo.FLAG_INSTALLED) != 0

    companion object {
        // android.os.UserHandle / Process constants (AOSP), stable since Android 4.2.
        private const val PER_USER_RANGE = 100_000
        private const val FIRST_APPLICATION_UID = 10_000
        private const val LAST_APPLICATION_UID = 19_999
        private const val FIRST_SDK_SANDBOX_UID = 20_000
        private const val LAST_SDK_SANDBOX_UID = 29_999
        private const val FIRST_ISOLATED_RANGE_UID = 90_000 // app-zygote + isolated processes
        private const val LAST_ISOLATED_UID = 99_999
        private const val SDK_PREFIX = "sdk:"
    }
}
