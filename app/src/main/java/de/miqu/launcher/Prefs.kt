package de.miqu.launcher

import android.content.Context
import android.content.SharedPreferences

class Prefs(ctx: Context) {
    private val sp: SharedPreferences =
        ctx.getSharedPreferences("miqu_launcher", Context.MODE_PRIVATE)

    fun slot(i: Int): TileType =
        TileType.fromId(sp.getString("slot_$i", null) ?: DEFAULT_SLOTS[i])

    fun setSlot(i: Int, type: TileType) {
        sp.edit().putString("slot_$i", type.id).apply()
    }

    var navPackage: String?
        get() = sp.getString("nav_pkg", null)
        set(v) {
            sp.edit().putString("nav_pkg", v).apply()
        }

    var mediaPackage: String?
        get() = sp.getString("media_pkg", null)
        set(v) {
            sp.edit().putString("media_pkg", v).apply()
        }

    var autoStartNav: Boolean
        get() = sp.getBoolean("nav_auto", true)
        set(v) {
            sp.edit().putBoolean("nav_auto", v).apply()
        }

    var favorites: List<String>
        get() = (sp.getString("favs", "") ?: "").split(",").filter { it.isNotBlank() }
        set(v) {
            sp.edit().putString("favs", v.joinToString(",")).apply()
        }

    companion object {
        // Slot 0 = grosse Kachel links, Slot 1-4 = 2x2 rechts
        val DEFAULT_SLOTS = listOf("navi", "clock", "weather", "media", "speed")
        const val SLOT_COUNT = 5
    }
}
