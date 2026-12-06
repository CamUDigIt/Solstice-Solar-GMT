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
import com.solstice.gmt.tile.AirportTileService

class AirportPickerActivity : Activity() {

    private var selectedRegion: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showRegionPicker()
    }

    private fun showRegionPicker() {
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
                title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16f)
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
                    title.text = "$prefix${item.code} - ${item.city}"
                    subtitle.text = "${item.name}, ${item.country}"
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

            // Request update for Complication and Tile
            try {
                val requester = ComplicationDataSourceUpdateRequester.create(
                    this,
                    ComponentName(this, AirportComplicationService::class.java)
                )
                requester.requestUpdateAll()
            } catch (e: Exception) {
                // Ignore if complications not active
            }

            try {
                TileService.getUpdater(this)
                    .requestUpdate(AirportTileService::class.java)
            } catch (e: Exception) {
                // Ignore if tile not active
            }

            finish()
        }

        setContentView(listView)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (selectedRegion != null) {
            selectedRegion = null
            showRegionPicker()
        } else {
            super.onBackPressed()
        }
    }
}
