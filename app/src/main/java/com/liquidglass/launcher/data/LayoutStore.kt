package com.liquidglass.launcher.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Loads all launchable apps on the device and persists multi-page home screen layout
 * (including dock and glass folders). Strictly NO app drawer — every app is placed
 * directly on home screen pages.
 */
class LayoutStore(private val context: Context, private val prefs: Prefs) {

    private val layoutFile = File(context.filesDir, "home_layout_v1.json")

    val pages: MutableList<MutableList<HomeItem>> = mutableListOf()
    val dock: MutableList<HomeItem.AppShortcut> = mutableListOf()
    private val appMap: MutableMap<String, AppEntry> = LinkedHashMap()

    fun getApp(key: String): AppEntry? = appMap[key]
    fun getAllApps(): List<AppEntry> = appMap.values.toList()

    fun getDisplayLabel(shortcut: HomeItem.AppShortcut): String {
        val custom = shortcut.customLabel ?: prefs.getCustomLabel(shortcut.key)
        if (!custom.isNullOrBlank()) return custom
        return appMap[shortcut.key]?.label ?: shortcut.packageName.substringAfterLast('.')
    }

    fun getFirstPageCapacity(): Int {
        // Reserve top rows on Page 0 for the Depth Clock & Rainbow Search Pill!
        val cols = prefs.gridCols
        val rows = prefs.gridRows
        val reservedRows = if (prefs.showHomeClock) 2 else 0
        val usableRows = maxOf(2, rows - reservedRows)
        return cols * usableRows
    }

    fun getPageCapacity(): Int = prefs.gridCols * prefs.gridRows

    fun loadInstalledAndSync() {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

        val myPkg = context.packageName
        val hidden = prefs.getHiddenApps()
        val found = LinkedHashMap<String, AppEntry>()
        for (ri in resolved) {
            val ai = ri.activityInfo ?: continue
            val pkg = ai.packageName
            if (pkg == myPkg) continue // Settings is accessible directly from home/gestures
            val label = try {
                ri.loadLabel(pm).toString().trim().ifEmpty { pkg }
            } catch (_: Exception) {
                pkg
            }
            val entry = AppEntry(pkg, ai.name, label)
            found[entry.key] = entry
        }

        appMap.clear()
        found.values.sortedBy { it.label.lowercase() }.forEach { appMap[it.key] = it }

        val loadedFromDisk = readFromDisk()
        if (!loadedFromDisk || (pages.isEmpty() && dock.isEmpty())) {
            buildFreshLayout(hidden)
        } else {
            reconcileWithInstalled(hidden)
        }
        save()
    }

    private fun buildFreshLayout(hidden: Set<String>) {
        pages.clear()
        dock.clear()

        val visibleApps = appMap.values.filter { it.packageName !in hidden }
        val dockTargets = pickDefaultDockApps(visibleApps, prefs.dockCount)
        val dockKeys = dockTargets.map { it.key }.toSet()
        dockTargets.forEach { entry ->
            dock.add(HomeItem.AppShortcut(newId(), entry.packageName, entry.activityName))
        }

        // Prioritize popular visual showcase apps on Page 0 (matches reference photos!)
        val priorityHints = listOf(
            "instagram", "youtube", "chrome", "browser", "photos", "gallery",
            "gmail", "mail", "calculator", "calc", "whatsapp", "camera",
            "spotify", "music", "settings", "clock", "maps", "play"
        )
        val remaining = visibleApps.filter { it.key !in dockKeys }.sortedBy { entry ->
            val hay = (entry.packageName + " " + entry.label).lowercase()
            val idx = priorityHints.indexOfFirst { hay.contains(it) }
            if (idx >= 0) String.format("%02d_%s", idx, entry.label.lowercase())
            else "99_${entry.label.lowercase()}"
        }

        var cursor = 0
        var pageIdx = 0
        while (cursor < remaining.size) {
            val cap = if (pageIdx == 0) getFirstPageCapacity() else getPageCapacity()
            val list = mutableListOf<HomeItem>()
            var added = 0
            while (added < cap && cursor < remaining.size) {
                val e = remaining[cursor++]
                list.add(HomeItem.AppShortcut(newId(), e.packageName, e.activityName))
                added++
            }
            pages.add(list)
            pageIdx++
        }
        if (pages.isEmpty()) pages.add(mutableListOf())
    }

    private fun pickDefaultDockApps(apps: List<AppEntry>, count: Int): List<AppEntry> {
        val buckets = listOf(
            listOf("dialer", "phone", "telecom", "incallui"),
            listOf("mms", "messaging", "messages", "whatsapp"),
            listOf("chrome", "browser", "firefox", "opera", "brave"),
            listOf("camera", "cam"),
            listOf("photos", "gallery")
        )
        val chosen = mutableListOf<AppEntry>()
        val used = HashSet<String>()
        for (keywords in buckets) {
            if (chosen.size >= count) break
            val match = apps.firstOrNull { app ->
                app.key !in used && keywords.any { kw ->
                    app.packageName.lowercase().contains(kw) || app.label.lowercase().contains(kw)
                }
            }
            if (match != null) {
                chosen.add(match)
                used.add(match.key)
            }
        }
        for (app in apps) {
            if (chosen.size >= count) break
            if (app.key !in used) {
                chosen.add(app)
                used.add(app.key)
            }
        }
        return chosen
    }

    private fun reconcileWithInstalled(hidden: Set<String>) {
        val validKeys = appMap.keys
        val placedKeys = HashSet<String>()

        dock.removeAll { it.key !in validKeys || it.packageName in hidden }
        while (dock.size > prefs.dockCount) {
            val extra = dock.removeAt(dock.lastIndex)
            appendToPages(extra)
        }
        dock.forEach { placedKeys.add(it.key) }

        val iterPages = pages.iterator()
        while (iterPages.hasNext()) {
            val p = iterPages.next()
            val itemIter = p.iterator()
            while (itemIter.hasNext()) {
                when (val item = itemIter.next()) {
                    is HomeItem.AppShortcut -> {
                        if (item.key !in validKeys || item.packageName in hidden || item.key in placedKeys) {
                            itemIter.remove()
                        } else placedKeys.add(item.key)
                    }
                    is HomeItem.FolderItem -> {
                        item.items.removeAll {
                            it.key !in validKeys || it.packageName in hidden || it.key in placedKeys
                        }
                        item.items.forEach { placedKeys.add(it.key) }
                        if (item.items.isEmpty()) itemIter.remove()
                    }
                }
            }
            if (p.isEmpty() && pages.size > 1) iterPages.remove()
        }

        // Add any newly installed or unhidden apps directly onto the home screen
        for (app in appMap.values) {
            if (app.packageName in hidden || app.key in placedKeys) continue
            appendToPages(HomeItem.AppShortcut(newId(), app.packageName, app.activityName))
            placedKeys.add(app.key)
        }

        if (pages.isEmpty()) pages.add(mutableListOf())
    }

    fun appendToPages(item: HomeItem) {
        for (i in pages.indices) {
            val cap = if (i == 0) getFirstPageCapacity() else getPageCapacity()
            if (pages[i].size < cap) {
                pages[i].add(item)
                return
            }
        }
        pages.add(mutableListOf(item))
    }

    fun reflowForGridChange() {
        val all = mutableListOf<HomeItem>()
        pages.forEach { all.addAll(it) }
        pages.clear()
        var cursor = 0
        var pageIdx = 0
        while (cursor < all.size) {
            val cap = if (pageIdx == 0) getFirstPageCapacity() else getPageCapacity()
            val p = mutableListOf<HomeItem>()
            var count = 0
            while (count < cap && cursor < all.size) {
                p.add(all[cursor++])
                count++
            }
            pages.add(p)
            pageIdx++
        }
        if (pages.isEmpty()) pages.add(mutableListOf())
        save()
    }

    fun resetLayout() {
        if (layoutFile.exists()) layoutFile.delete()
        buildFreshLayout(prefs.getHiddenApps())
        save()
    }

    fun moveItemToDock(item: HomeItem.AppShortcut, pageIndex: Int): Boolean {
        if (dock.any { it.key == item.key }) return false
        pages.getOrNull(pageIndex)?.removeAll { it.id == item.id }
        if (dock.size >= prefs.dockCount) {
            val evicted = dock.removeAt(dock.lastIndex)
            appendToPages(evicted)
        }
        dock.add(item)
        save()
        return true
    }

    fun moveDockItemToHome(item: HomeItem.AppShortcut) {
        dock.removeAll { it.id == item.id }
        appendToPages(item)
        save()
    }

    fun createOrMergeFolder(pageIndex: Int, dragged: HomeItem.AppShortcut, target: HomeItem): Boolean {
        val page = pages.getOrNull(pageIndex) ?: return false
        if (dragged.id == target.id) return false
        val tIdx = page.indexOfFirst { it.id == target.id }
        if (tIdx < 0) return false
        page.removeAll { it.id == dragged.id }
        val updatedIdx = page.indexOfFirst { it.id == target.id }
        if (updatedIdx < 0) return false
        when (target) {
            is HomeItem.FolderItem -> {
                if (target.items.none { it.key == dragged.key }) target.items.add(dragged)
            }
            is HomeItem.AppShortcut -> {
                val folder = HomeItem.FolderItem(
                    id = newId(),
                    name = "Glass Folder",
                    items = mutableListOf(target, dragged)
                )
                page[updatedIdx] = folder
            }
        }
        save()
        return true
    }

    fun removeFromFolder(folder: HomeItem.FolderItem, shortcut: HomeItem.AppShortcut, pageIndex: Int) {
        folder.items.removeAll { it.id == shortcut.id }
        appendToPages(shortcut)
        if (folder.items.size == 1) {
            val page = pages.getOrNull(pageIndex)
            val idx = page?.indexOfFirst { it.id == folder.id } ?: -1
            if (idx >= 0) page!![idx] = folder.items.first()
        } else if (folder.items.isEmpty()) {
            pages.forEach { it.removeAll { item -> item.id == folder.id } }
        }
        save()
    }

    fun save() {
        try {
            val root = JSONObject()
            val dockArr = JSONArray()
            for (d in dock) dockArr.put(serializeShortcut(d))
            root.put("dock", dockArr)

            val pagesArr = JSONArray()
            for (p in pages) {
                val pArr = JSONArray()
                for (item in p) {
                    when (item) {
                        is HomeItem.AppShortcut -> pArr.put(serializeShortcut(item))
                        is HomeItem.FolderItem -> {
                            val fObj = JSONObject()
                            fObj.put("type", "folder")
                            fObj.put("id", item.id)
                            fObj.put("name", item.name)
                            val fItems = JSONArray()
                            item.items.forEach { fItems.put(serializeShortcut(it)) }
                            fObj.put("items", fItems)
                            pArr.put(fObj)
                        }
                    }
                }
                pagesArr.put(pArr)
            }
            root.put("pages", pagesArr)
            layoutFile.writeText(root.toString())
            prefs.layoutVersion = System.currentTimeMillis()
        } catch (_: Exception) {
        }
    }

    private fun serializeShortcut(s: HomeItem.AppShortcut): JSONObject = JSONObject().apply {
        put("type", "app")
        put("id", s.id)
        put("pkg", s.packageName)
        put("act", s.activityName)
        if (!s.customLabel.isNullOrBlank()) put("lbl", s.customLabel)
    }

    private fun readFromDisk(): Boolean {
        if (!layoutFile.exists()) return false
        return try {
            val root = JSONObject(layoutFile.readText())
            dock.clear()
            pages.clear()
            val dockArr = root.optJSONArray("dock") ?: JSONArray()
            for (i in 0 until dockArr.length()) {
                val o = dockArr.getJSONObject(i)
                dock.add(parseShortcut(o))
            }
            val pagesArr = root.optJSONArray("pages") ?: JSONArray()
            for (i in 0 until pagesArr.length()) {
                val pArr = pagesArr.getJSONArray(i)
                val list = mutableListOf<HomeItem>()
                for (j in 0 until pArr.length()) {
                    val o = pArr.getJSONObject(j)
                    if (o.optString("type") == "folder") {
                        val fItems = mutableListOf<HomeItem.AppShortcut>()
                        val fiArr = o.optJSONArray("items") ?: JSONArray()
                        for (k in 0 until fiArr.length()) fItems.add(parseShortcut(fiArr.getJSONObject(k)))
                        list.add(HomeItem.FolderItem(o.optString("id", newId()), o.optString("name", "Folder"), fItems))
                    } else {
                        list.add(parseShortcut(o))
                    }
                }
                if (list.isNotEmpty()) pages.add(list)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun parseShortcut(o: JSONObject): HomeItem.AppShortcut = HomeItem.AppShortcut(
        id = o.optString("id", newId()),
        packageName = o.getString("pkg"),
        activityName = o.getString("act"),
        customLabel = o.optString("lbl").takeIf { it.isNotBlank() }
    )

    private fun newId(): String = UUID.randomUUID().toString().take(8)
}
