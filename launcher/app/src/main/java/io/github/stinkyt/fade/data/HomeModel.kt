package io.github.stinkyt.fade.data

import org.json.JSONArray
import org.json.JSONObject

/** One row on the home screen: a pinned app or a folder of apps. Apps are identified by [AppInfo.key]. */
sealed interface HomeItem {
    data class App(val key: String) : HomeItem
    data class Folder(val id: String, var name: String, val apps: MutableList<String> = mutableListOf()) : HomeItem
}

/** What's pinned to home, in order, plus hidden apps. Pure data, no Android. */
class HomeModel(
    val items: MutableList<HomeItem> = mutableListOf(),
    val hidden: MutableSet<String> = mutableSetOf(),
) {
    val folders: List<HomeItem.Folder> get() = items.filterIsInstance<HomeItem.Folder>()

    fun isPinned(key: String) = items.any { it is HomeItem.App && it.key == key }

    fun pin(key: String) {
        if (!isPinned(key)) items.add(HomeItem.App(key))
    }

    fun unpin(key: String) {
        items.removeAll { it is HomeItem.App && it.key == key }
    }

    /** Moves the row at [index] up (-1) or down (+1). */
    fun move(index: Int, delta: Int) {
        val to = index + delta
        if (index !in items.indices || to !in items.indices) return
        val item = items.removeAt(index)
        items.add(to, item)
    }

    fun addFolder(name: String): HomeItem.Folder {
        var n = 1
        while (items.any { it is HomeItem.Folder && it.id == "f$n" }) n++
        return HomeItem.Folder("f$n", name.trim().ifEmpty { "Folder" }).also { items.add(it) }
    }

    fun folder(id: String) = folders.firstOrNull { it.id == id }

    fun addToFolder(id: String, key: String) {
        val f = folder(id) ?: return
        if (key !in f.apps) f.apps.add(key)
    }

    fun removeFromFolder(id: String, key: String) {
        folder(id)?.apps?.remove(key)
    }

    fun deleteFolder(id: String) {
        items.removeAll { it is HomeItem.Folder && it.id == id }
    }

    /**
     * Bulk edit from a checklist: the folder ends up holding the [checked] apps. [shown] is every
     * app the checklist offered; anything else already in the folder is left alone. Newly added
     * apps are moved, so they're unpinned from home and taken out of other folders.
     */
    fun setFolderApps(id: String, checked: Set<String>, shown: Set<String>) {
        val f = folder(id) ?: return
        val added = checked.filter { it in shown && it !in f.apps }
        f.apps.removeAll { it in shown && it !in checked }
        f.apps.addAll(added)
        items.removeAll { it is HomeItem.App && it.key in added }
        folders.filter { it !== f }.forEach { it.apps.removeAll(added) }
    }

    /** Bulk edit of the apps pinned directly to home. Newly pinned apps are moved out of folders. */
    fun setPinned(checked: Set<String>, shown: Set<String>) {
        val added = checked.filter { it in shown && !isPinned(it) }
        items.removeAll { it is HomeItem.App && it.key in shown && it.key !in checked }
        added.forEach { key ->
            folders.forEach { it.apps.remove(key) }
            pin(key)
        }
    }

    /** Bulk edit of the apps hidden from the all-apps list. */
    fun setHidden(checked: Set<String>, shown: Set<String>) {
        hidden.removeAll { it in shown && it !in checked }
        hidden.addAll(checked.filter { it in shown })
    }

    /** Where an app currently lives, e.g. "Home" or "Media, hidden"; null if nowhere. */
    fun placeOf(key: String): String? {
        val places = ArrayList<String>()
        if (isPinned(key)) places.add("Home")
        folders.filter { key in it.apps }.forEach { places.add(it.name) }
        if (key in hidden) places.add("hidden")
        return places.joinToString(", ").ifEmpty { null }
    }

    /** Drops every reference to keys matching [gone] (used when an app is uninstalled). */
    fun forget(gone: (String) -> Boolean) {
        items.removeAll { it is HomeItem.App && gone(it.key) }
        folders.forEach { f -> f.apps.removeAll(gone) }
        hidden.removeAll(gone)
    }

    fun toJson(): String = JSONObject().apply {
        put("items", JSONArray().also { arr ->
            items.forEach { item ->
                arr.put(when (item) {
                    is HomeItem.App -> JSONObject().put("app", item.key)
                    is HomeItem.Folder -> JSONObject().put("folder", item.id).put("name", item.name)
                        .put("apps", JSONArray(item.apps))
                })
            }
        })
        put("hidden", JSONArray(hidden.sorted()))
    }.toString()

    companion object {
        fun fromJson(json: String?): HomeModel {
            val model = HomeModel()
            if (json.isNullOrEmpty()) return model
            try {
                val root = JSONObject(json)
                val arr = root.optJSONArray("items") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    if (o.has("app")) {
                        model.items.add(HomeItem.App(o.getString("app")))
                    } else if (o.has("folder")) {
                        val apps = o.optJSONArray("apps") ?: JSONArray()
                        model.items.add(HomeItem.Folder(o.getString("folder"), o.optString("name", "Folder"),
                            MutableList(apps.length()) { apps.getString(it) }))
                    }
                }
                val hidden = root.optJSONArray("hidden") ?: JSONArray()
                for (i in 0 until hidden.length()) model.hidden.add(hidden.getString(i))
            } catch (e: Exception) {
                // Corrupt data: start clean rather than crash the home screen.
                return HomeModel()
            }
            return model
        }
    }
}
