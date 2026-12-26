package com.andle.platform.apps

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Xml
import dagger.hilt.android.qualifiers.ApplicationContext
import org.xmlpull.v1.XmlPullParser
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Loads icons from ADW-compatible third-party icon packs (the de-facto format supported by most
 * launchers): `<pack>/res/xml/appfilter.xml` maps `ComponentInfo{pkg/activity}` to a drawable name.
 */
@Singleton
class IconPackManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val packageManager: PackageManager = context.packageManager
    private val mappings = ConcurrentHashMap<String, Map<String, String>>()
    private val fallbackBacks = ConcurrentHashMap<String, List<String>>()

    fun iconFor(packPackage: String, packageName: String, activityName: String): Drawable? {
        val mapping = mappings.getOrPut(packPackage) { parseAppFilter(packPackage) }
        val fullKey = normalizeComponent(packageName, activityName)
        val drawableName = mapping[fullKey]
            ?: mapping[normalizeComponent(packageName, ".Main")]
            ?: lookupByActivityTail(mapping, packageName, activityName)
            ?: return null
        val resources = runCatching { packageManager.getResourcesForApplication(packPackage) }.getOrNull() ?: return null
        val resId = runCatching { resources.getIdentifier(drawableName, "drawable", packPackage) }.getOrDefault(0)
        if (resId == 0) return null
        return runCatching { resources.getDrawable(resId, context.theme) }.getOrNull()
    }

    private fun lookupByActivityTail(mapping: Map<String, String>, packageName: String, activityName: String): String? {
        if (activityName.isEmpty()) return null
        return mapping.entries.firstOrNull { (key, _) ->
            key.startsWith("$packageName/") && key.endsWith(activityName.substringAfterLast('.'))
        }?.value
    }

    private fun normalizeComponent(packageName: String, className: String): String {
        val fullClass = when {
            className.isEmpty() -> packageName
            className.startsWith(".") -> packageName + className
            !className.contains('.') -> "$packageName.$className"
            else -> className
        }
        return "$packageName/$fullClass"
    }

    private fun parseAppFilter(packPackage: String): Map<String, String> {
        val result = HashMap<String, String>()
        runCatching {
            val resources: Resources = packageManager.getResourcesForApplication(packPackage)
            val resId = resources.getIdentifier("appfilter", "xml", packPackage)
            if (resId == 0) return result
            val parser = resources.getXml(resId)
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "item") {
                    val component = parser.getAttributeValue(null, "component")
                    val drawable = parser.getAttributeValue(null, "drawable")
                    if (component != null && drawable != null) {
                        componentKey(component)?.let { result[it] = drawable }
                    }
                }
                event = parser.next()
            }
        }
        return result
    }

    /** Turns `ComponentInfo{pkg/com.foo.Activity}` or `ComponentInfo{pkg/.Activity}` into `pkg/full.Activity`. */
    private fun componentKey(component: String): String? {
        val inner = component.substringAfter('{', "").substringBefore('}', "")
        if (!inner.contains('/')) return null
        val pkg = inner.substringBefore('/')
        val cls = inner.substringAfter('/')
        return normalizeComponent(pkg, cls)
    }
}
