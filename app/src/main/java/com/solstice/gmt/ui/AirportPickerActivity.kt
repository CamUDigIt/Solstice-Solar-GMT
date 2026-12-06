package com.solstice.gmt.ui

import android.app.Activity
import android.content.ComponentName
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.TextView
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import androidx.wear.tiles.TileService
import com.solstice.gmt.complication.AirportComplicationService
import com.solstice.gmt.data.Airport
import com.solstice.gmt.data.AirportRepository
import com.solstice.gmt.data.ColorwayTheme
import com.solstice.gmt.tile.AirportTileService

class AirportPickerActivity : Activity() {

    private var currentMode = MODE_MAIN
    private var selectedRegion: String? = null

    companion object {
        private const val MODE_MAIN = 0
        private const val MODE_REGIONS = 1
        private const val MODE_AIRPORTS = 2
        private const val MODE_THEMES = 3
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showMainMenu()
    }

    private fun showMainMenu() {
        currentMode = MODE_MAIN
        val listView = ListView(this).apply {
            divider = null
            dividerHeight = 12
        }

        val menuItems = listOf("📍 Select Airport Region", "🎨 Select Tile Theme Color")

        val adapter = object : ArrayAdapter<String>(
            this,
            android.R.layout.simple_list_item_1,
            android.R.id.text1,
            menuItems
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent)
                val title = view.findViewById<TextView>(android.R.id.text1)
                title.text = getItem(position)
                title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15f)
                title.setTextColor(0xFF8ADDB7.toInt())
                return view
            }
        }

        listView.adapter = adapter
        listView.setOnItemClickListener { _, _, position, _ ->
            if (position == 0) {
                showRegionPicker()
            } else {
                showThemePicker()
            }
        }

        setContentView(listView)
    }

    private fun showRegionPicker() {
        currentMode = MODE_REGIONS
        val listView = ListView(this).apply {
            divider = null
            dividerHeight = 12
        }

        val regions = AirportRepository.REGIONS

        val adapter = object : ArrayAdapter<String>(
            this,
            android.R.layout.simple_list_item_1,
            android.R.id.text1,
            regions
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent)
                val title = view.findViewById<TextView>(android.R.id.text1)
                val region = getItem(position) ?: ""
                val icon = when (region) {
                    "Americas" -> "🌎 "
                    "Europe" -> "🌍 "
                    "Asia & Pacific" -> "🌏 "
                    "Middle East & Africa" -> "🌍 "
                    else -> "📍 "
                }
                title.text = "$icon$region"
                title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15f)
                title.setTextColor(0xFF8ADDB7.toInt())
                return view
            }
        }

        listView.adapter = adapter
        listView.setOnItemClickListener { _, _, position, _ ->
            selectedRegion = regions[position]
            showAirportPickerForRegion(selectedRegion!!)
        }

        setContentView(listView)
    }

    private fun showAirportPickerForRegion(region: String) {
        currentMode = MODE_AIRPORTS
        val listView = ListView(this).apply {
            divider = null
            dividerHeight = 8
        }

        val airports = AirportRepository.getAirportsForRegion(region)
        val currentAirport = AirportRepository.getSelectedAirport(this)

        val adapter = object : ArrayAdapter<Airport>(
            this,
            android.R.layout.simple_list_item_2,
            android.R.id.text1,
            airports
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent)
                val item = getItem(position)
                val title = view.findViewById<TextView>(android.R.id.text1)
                val subtitle = view.findViewById<TextView>(android.R.id.text2)

                if (item != null) {
                    val isSelected = item.code.equals(currentAirport.code, ignoreCase = true)
                    val prefix = if (isSelected) "✓ " else ""
                    val utcOffset = AirportRepository.getUtcOffsetString(item)
                    title.text = "$prefix${item.code} - ${item.city}"
                    subtitle.text = "${item.country} • $utcOffset"
                    title.setTextColor(if (isSelected) 0xFF8ADDB7.toInt() else 0xFFFFFFFF.toInt())
                    subtitle.setTextColor(0xFF9EA2A8.toInt())
                }
                return view
            }
        }

        listView.adapter = adapter
        listView.setOnItemClickListener { _, _, position, _ ->
            val selected = airports[position]
            AirportRepository.setSelectedAirport(this, selected.code)
            notifyUpdatesAndFinish()
        }

        setContentView(listView)
    }

    private fun showThemePicker() {
        currentMode = MODE_THEMES
        val listView = ListView(this).apply {
            divider = null
            dividerHeight = 8
        }

        val themes = AirportRepository.COLORWAY_THEMES
        val currentTheme = AirportRepository.getSelectedTheme(this)

        val adapter = object : ArrayAdapter<ColorwayTheme>(
            this,
            android.R.layout.simple_list_item_1,
            android.R.id.text1,
            themes
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val view = super.getView(position, convertView, parent)
                val title = view.findViewById<TextView>(android.R.id.text1)
                val item = getItem(position)

                if (item != null) {
                    val isSelected = item.id.equals(currentTheme.id, ignoreCase = true)
                    val prefix = if (isSelected) "✓ " else "🎨 "
                    title.text = "$prefix${item.name}"
                    title.setTextColor(item.accentColor)
                    title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15f)
                }
                return view
            }
        }

        listView.adapter = adapter
        listView.setOnItemClickListener { _, _, position, _ ->
            val selected = themes[position]
            AirportRepository.setSelectedTheme(this, selected.id)
            notifyUpdatesAndFinish()
        }

        setContentView(listView)
    }

    private fun notifyUpdatesAndFinish() {
        try {
            val requester = ComplicationDataSourceUpdateRequester.create(
                this,
                ComponentName(this, AirportComplicationService::class.java)
            )
            requester.requestUpdateAll()
        } catch (e: Exception) {
            // Ignore
        }

        try {
            TileService.getUpdater(this)
                .requestUpdate(AirportTileService::class.java)
        } catch (e: Exception) {
            // Ignore
        }

        finish()
    }
}
