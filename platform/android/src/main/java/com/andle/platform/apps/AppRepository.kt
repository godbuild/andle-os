package com.andle.platform.apps

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.andle.core.common.classifier.AppCategoryClassifier
import com.andle.core.common.model.AppCategory
import com.andle.core.common.model.InstalledApp
import com.andle.core.common.model.appKeyActivity
import com.andle.core.common.model.appKeyPackage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

@Singleton
class AppRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val iconPackManager: IconPackManager,
) {
    private val packageManager: PackageManager = context.packageManager
    val packageName: String = context.packageName
    private val iconCache = LruCache<String, ImageBitmap>(240)
    private val labelCache = LruCache<String, String>(240)

    @Volatile
    private var iconPackPackage: String = ""

    val installedApps: Flow<List<InstalledApp>> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                trySend(loadLaunchableApps())
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        trySend(loadLaunchableApps())
        awaitClose { runCatching { context.unregisterReceiver(receiver) } }
    }.flowOn(Dispatchers.IO).distinctUntilChanged()

    fun appVersionName(): String = runCatching {
        packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0.0"
    }.getOrDefault("1.0.0")

    fun appVersionCode(): Long = runCatching {
        val info = packageManager.getPackageInfo(packageName, 0)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    }.getOrDefault(1L)

    fun setIconPack(packageName: String) {
        if (packageName == iconPackPackage) return
        iconPackPackage = packageName
        iconCache.evictAll()
    }

    fun availableIconPacks(): List<com.andle.core.common.model.IconPackInfo> {
        val intents = listOf(
            Intent("org.adw.launcher.THEMES"),
            Intent("com.gau.go.launcherex.theme"),
        )
        val pm = packageManager
        return intents.flatMap { intent ->
            runCatching { pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY) }.getOrDefault(emptyList())
        }.map { resolveInfo ->
            com.andle.core.common.model.IconPackInfo(
                packageName = resolveInfo.activityInfo.packageName,
                label = runCatching { resolveInfo.loadLabel(pm).toString() }.getOrDefault(resolveInfo.activityInfo.packageName),
            )
        }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
    }

    private fun loadLaunchableApps(): List<InstalledApp> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching { packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL) }
            .getOrDefault(emptyList())
        return resolved.mapNotNull { info ->
            val activity = info.activityInfo ?: return@mapNotNull null
            val appInfo = activity.applicationInfo ?: return@mapNotNull null
            val label = runCatching { info.loadLabel(packageManager).toString() }
                .getOrDefault(activity.packageName)
            val category = AppCategoryClassifier.classify(
                packageName = activity.packageName,
                label = label,
                platformCategory = appInfo.category,
            )
            InstalledApp(
                packageName = activity.packageName,
                activityName = activity.name,
                label = label,
                category = category,
                isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
            )
        }.distinctBy { it.appKey }.sortedBy { it.label.lowercase() }
    }

    fun launchApp(appKey: String): Boolean {
        val intent = launchIntent(appKey) ?: return false
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    /** Opens a package's launcher activity, used for notifications the Dynamic Bar shows. */
    fun launchPackage(packageName: String): Boolean {
        val intent = packageManager.getLaunchIntentForPackage(packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?: return false
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun launchIntent(appKey: String): Intent? {
        val pkg = appKey.appKeyPackage
        val activity = appKey.appKeyActivity
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        if (activity.isNotEmpty()) intent.setClassName(pkg, activity)
        if (intent.resolveActivity(packageManager) != null) return intent
        return packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun resolveApp(appKey: String): InstalledApp? {
        val pkg = appKey.appKeyPackage
        val activity = appKey.appKeyActivity
        return runCatching {
            val info = packageManager.getActivityInfo(ComponentName(pkg, activity), 0)
            val label = info.loadLabel(packageManager).toString()
            val appInfo = info.applicationInfo
            InstalledApp(
                packageName = pkg,
                activityName = activity,
                label = label,
                category = AppCategoryClassifier.classify(pkg, label, appInfo.category),
                isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
            )
        }.getOrNull()
    }

    fun appLabel(packageName: String): String {
        labelCache.get(packageName)?.let { return it }
        val label = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0)).toString() }
            .getOrDefault(packageName)
        labelCache.put(packageName, label)
        return label
    }

    fun iconFor(appKey: String, sizePx: Int): ImageBitmap? {
        val pkg = appKey.appKeyPackage
        val activity = appKey.appKeyActivity
        return loadIcon(pkg, activity, sizePx)
    }

    /** App icon for a package (used by the Dynamic Bar for notification activity). */
    fun iconForPackage(packageName: String, sizePx: Int): ImageBitmap? = loadIcon(packageName, "", sizePx)

    fun loadIcon(packageName: String, activityName: String, sizePx: Int): ImageBitmap? {
        val target = max(sizePx, 1)
        val key = "$packageName/$activityName@$target"
        iconCache.get(key)?.let { return it }
        val packDrawable = iconPackPackage.takeIf { it.isNotEmpty() }?.let { pack ->
            runCatching { iconPackManager.iconFor(pack, packageName, activityName) }.getOrNull()
        }
        val drawable = packDrawable ?: runCatching {
            val component = ComponentName(packageName, activityName)
            if (activityName.isNotEmpty()) {
                packageManager.getActivityIcon(component)
            } else {
                packageManager.getApplicationIcon(packageName)
            }
        }.getOrNull() ?: runCatching { packageManager.getApplicationIcon(packageName) }.getOrNull() ?: return null
        val bitmap = runCatching { drawable.toBitmap(target, target).asImageBitmap() }.getOrNull() ?: return null
        iconCache.put(key, bitmap)
        return bitmap
    }

    /**
     * Best-effort split-screen launch: starts the first app and asks Android to launch the second
     * one adjacent to it. The system (and the apps themselves) decide whether split-screen engages.
     */
    fun startSplitScreen(firstKey: String, secondKey: String): Boolean {
        val firstIntent = launchIntent(firstKey) ?: return false
        val secondIntent = launchIntent(secondKey) ?: return false
        secondIntent.addFlags(
            Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT or
                Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_MULTIPLE_TASK,
        )
        return runCatching {
            context.startActivity(firstIntent)
            context.startActivity(secondIntent)
            true
        }.getOrDefault(false)
    }

    fun appDetailsIntent(packageName: String): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun uninstallIntent(packageName: String): Intent =
        Intent(Intent.ACTION_DELETE, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun openSystemSettings(intent: Intent): Boolean = runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)

    fun withCategory(app: InstalledApp, category: AppCategory): InstalledApp = app.copy(category = category)
}
