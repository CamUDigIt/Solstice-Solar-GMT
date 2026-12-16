package com.solstice.gmt.ui

import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.solstice.gmt.complication.AirportComplicationService
import com.solstice.gmt.data.Airport
import com.solstice.gmt.data.AirportRepository
import com.solstice.gmt.tile.AirportTileService

class AirportPickerActivity : ComponentActivity() {

    private var selectedRegion: String? = null

    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            if (selectedRegion != null) {
                selectedRegion = null
                isEnabled = false
                showRegionPicker()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, backCallback)
        showRegionPicker()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // Always start cleanly at the region list when reopened from launcher or tile
        selectedRegion = null
        backCallback.isEnabled = false
        showRegionPicker()
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private fun resolveSystemAccentColor(): Int {
        val fallback = AirportRepository.getSelectedTheme(this).accentColor
        return try {
            val resId = resources.getIdentifier("system_accent1_200", "color", "android")
            if (resId != 0) ContextCompat.getColor(this, resId) else fallback
        } catch (_: Exception) {
            fallback
        }
    }

    private fun pillDrawable(accentColor: Int, highlighted: Boolean): RippleDrawable {
        val fillColor = if (highlighted) {
            // Subtle dark tonal blend of the watch's system accent
            blendColors(0xFF1E242B.toInt(), accentColor, 0.16f)
        } else {
            0xFF1E242B.toInt()
        }
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(24).toFloat()
            setColor(fillColor)
            if (highlighted) {
                setStroke(dp(1), blendColors(0xFF1E242B.toInt(), accentColor, 0.55f))
            }
        }
        val rippleColor = ColorStateList.valueOf(
            Color.argb(60, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor))
        )
        return RippleDrawable(rippleColor, bg, null)
    }

    private fun blendColors(base: Int, overlay: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val r = (Color.red(base) * inv + Color.red(overlay) * ratio).toInt().coerceIn(0, 255)
        val g = (Color.green(base) * inv + Color.green(overlay) * ratio).toInt().coerceIn(0, 255)
        val b = (Color.blue(base) * inv + Color.blue(overlay) * ratio).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun createWearListView(headerTitle: String): ListView {
        val listView = ListView(this).apply {
            setBackgroundColor(Color.BLACK)
            divider = null
            dividerHeight = dp(6)
            clipToPadding = false
            setPadding(dp(14), dp(22), dp(14), dp(58))
            isVerticalScrollBarEnabled = true
            isScrollbarFadingEnabled = true
            overScrollMode = View.OVER_SCROLL_NEVER
            selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            isFocusable = true
            isFocusableInTouchMode = true
        }

        val header = TextView(this).apply {
            text = headerTitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(0xFFE8EAED.toInt())
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(12), dp(4), dp(12), dp(12))
        }
        listView.addHeaderView(header, null, false)
        return listView
    }

    private fun showRegionPicker() {
        val accentColor = resolveSystemAccentColor()
        val currentAirport = AirportRepository.getSelectedAirport(this)
        val regions = AirportRepository.REGIONS
        val listView = createWearListView("GMT Region")

        listView.adapter = object : BaseAdapter() {
            override fun getCount(): Int = regions.size
            override fun getItem(position: Int): String = regions[position]
            override fun getItemId(position: Int): Long = position.toLong()

            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val region = regions[position]
                val isActiveRegion = region.equals(currentAirport.region, ignoreCase = true)

                val container = (convertView as? LinearLayout) ?: LinearLayout(this@AirportPickerActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(48)
                    setPadding(dp(16), dp(11), dp(16), dp(11))

                    val titleView = TextView(this@AirportPickerActivity).apply {
                        id = android.R.id.text1
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                    }
                    val subtitleView = TextView(this@AirportPickerActivity).apply {
                        id = android.R.id.text2
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    }
                    addView(titleView)
                    addView(subtitleView)
                }

                container.background = pillDrawable(accentColor, isActiveRegion)

                val title = container.findViewById<TextView>(android.R.id.text1)
                val subtitle = container.findViewById<TextView>(android.R.id.text2)

                title.text = region
                title.setTextColor(if (isActiveRegion) accentColor else 0xFFFFFFFF.toInt())

                if (isActiveRegion) {
                    subtitle.visibility = View.VISIBLE
                    subtitle.text = "${currentAirport.code} · ${currentAirport.city}"
                    subtitle.setTextColor(0xFFB8BEC6.toInt())
                } else {
                    subtitle.visibility = View.GONE
                }

                return container
            }
        }

        listView.setOnItemClickListener { _, _, position, _ ->
            val index = position - listView.headerViewsCount
            if (index in regions.indices) {
                selectedRegion = regions[index]
                backCallback.isEnabled = true
                showAirportPickerForRegion(regions[index])
            }
        }

        setContentView(listView)
        listView.requestFocus()
    }

    private fun showAirportPickerForRegion(region: String) {
        val accentColor = resolveSystemAccentColor()
        val airports = AirportRepository.getAirportsForRegion(region)
        val currentAirport = AirportRepository.getSelectedAirport(this)
        val listView = createWearListView(region)

        listView.adapter = object : BaseAdapter() {
            override fun getCount(): Int = airports.size
            override fun getItem(position: Int): Airport = airports[position]
            override fun getItemId(position: Int): Long = position.toLong()

            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val item = airports[position]
                val isSelected = item.code.equals(currentAirport.code, ignoreCase = true)

                val container = (convertView as? LinearLayout) ?: LinearLayout(this@AirportPickerActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(52)
                    setPadding(dp(16), dp(10), dp(16), dp(10))

                    val titleView = TextView(this@AirportPickerActivity).apply {
                        id = android.R.id.text1
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    }
                    val subtitleView = TextView(this@AirportPickerActivity).apply {
                        id = android.R.id.text2
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                    }
                    addView(titleView)
                    addView(subtitleView)
                }

                container.background = pillDrawable(accentColor, isSelected)

                val title = container.findViewById<TextView>(android.R.id.text1)
                val subtitle = container.findViewById<TextView>(android.R.id.text2)

                val prefix = if (isSelected) "✓ " else ""
                val utcOffset = AirportRepository.getUtcOffsetString(item)
                title.text = "$prefix${item.code} · ${item.city}"
                subtitle.text = if (item.country.isNotEmpty()) "${item.country} · $utcOffset" else utcOffset

                title.setTextColor(if (isSelected) accentColor else 0xFFFFFFFF.toInt())
                subtitle.setTextColor(0xFFB8BEC6.toInt())

                return container
            }
        }

        listView.setOnItemClickListener { _, _, position, _ ->
            val index = position - listView.headerViewsCount
            if (index !in airports.indices) return@setOnItemClickListener
            val selected = airports[index]
            AirportRepository.setSelectedAirport(this, selected.code)

            try {
                val requester = ComplicationDataSourceUpdateRequester.create(
                    this,
                    ComponentName(this, AirportComplicationService::class.java)
                )
                requester.requestUpdateAll()
            } catch (_: Exception) {
                // Ignore if complications not active
            }

            try {
                TileService.getUpdater(this)
                    .requestUpdate(AirportTileService::class.java)
            } catch (_: Exception) {
                // Ignore if tile not active
            }

            finish()
        }

        setContentView(listView)

        val selectedIdx = airports.indexOfFirst { it.code.equals(currentAirport.code, ignoreCase = true) }
        if (selectedIdx > 0) {
            listView.setSelectionFromTop(selectedIdx + listView.headerViewsCount, dp(64))
        }
        listView.requestFocus()
    }
}
