package de.miqu.launcher

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.TilesOverlay
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import java.io.File

/**
 * Eingebaute Live-Karte (OpenStreetMap) mit Standort. Braucht kein Root und kein Freeform.
 * Unten links: Navi-App im Vollbild öffnen. Oben rechts: Kachel wechseln.
 */
class MapTile(ctx: Context, onOpenNav: () -> Unit, onChoose: () -> Unit) : Tile(ctx) {

    init {
        val conf = Configuration.getInstance()
        conf.load(ctx, ctx.getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
        conf.userAgentValue = ctx.packageName
        conf.osmdroidBasePath = File(ctx.filesDir, "osmdroid")
        conf.osmdroidTileCache = File(ctx.filesDir, "osmdroid/tiles")
    }

    private val map: MapView = MapView(ctx).apply {
        setTileSource(TileSourceFactory.MAPNIK)
        setMultiTouchControls(true)
        zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        controller.setZoom(17.0)
        // Dunkle Karte passend zum Launcher
        overlayManager.tilesOverlay.setColorFilter(TilesOverlay.INVERT_COLORS)
    }

    private val me = MyLocationNewOverlay(GpsMyLocationProvider(ctx), map).apply {
        setDrawAccuracyEnabled(false)
    }

    init {
        map.overlays.add(me)
    }

    private fun mapButton(res: Int, onClick: () -> Unit): ImageButton =
        ImageButton(ctx).apply {
            setImageResource(res)
            setColorFilter(Color.WHITE)
            background = roundedBg(0xCC18222B.toInt(), ctx.dp(28).toFloat())
            setOnClickListener { onClick() }
        }

    override val view: View = FrameLayout(ctx).apply {
        background = roundedBg(Colors.CARD, ctx.dp(28).toFloat())
        clipToOutline = true
        addView(map, FrameLayout.LayoutParams(MATCH, MATCH))
        addView(
            mapButton(android.R.drawable.ic_menu_directions, onOpenNav),
            FrameLayout.LayoutParams(ctx.dp(56), ctx.dp(56), Gravity.BOTTOM or Gravity.START)
                .apply { setMargins(ctx.dp(12), 0, 0, ctx.dp(12)) }
        )
        addView(
            mapButton(android.R.drawable.ic_menu_more, onChoose),
            FrameLayout.LayoutParams(ctx.dp(56), ctx.dp(56), Gravity.TOP or Gravity.END)
                .apply { setMargins(0, ctx.dp(12), ctx.dp(12), 0) }
        )
    }

    override fun onStart() {
        map.onResume()
        try {
            me.enableMyLocation()
            me.enableFollowLocation()
        } catch (e: Exception) {
            // Standort-Recht fehlt
        }
    }

    override fun onStop() {
        try {
            me.disableMyLocation()
        } catch (e: Exception) {
            // ignorieren
        }
        map.onPause()
    }
}
