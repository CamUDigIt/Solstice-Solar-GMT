package com.solstice.gmt.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.solstice.gmt.complication.AirportComplicationService
import com.solstice.gmt.data.Airport
import com.solstice.gmt.data.AirportRepository
import com.solstice.gmt.tile.AirportTileService
import com.solstice.gmt.tile.TileColorPalette

class AirportPickerActivity : ComponentActivity() {

    private sealed class Screen {
        data object Home : Screen()
        data object Search : Screen()
        data object Regions : Screen()
        data class RegionAirports(val region: String) : Screen()
    }

    private var currentScreen: Screen = Screen.Home

    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            when (currentScreen) {
                is Screen.RegionAirports -> showRegionPicker()
                is Screen.Regions, is Screen.Search -> showHomeScreen()
                is Screen.Home -> {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, backCallback)
        showHomeScreen()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        showHomeScreen()
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private fun pillDrawable(
        palette: TileColorPalette,
        highlighted: Boolean,
        accentBorder: Boolean = highlighted
    ): RippleDrawable {
        val fillColor = if (highlighted) palette.primaryContainer else palette.surfaceContainer
        val strokeColor = if (accentBorder) palette.primary else palette.outlineVariant
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(24).toFloat()
            setColor(fillColor)
            setStroke(dp(1), strokeColor)
        }
        val rippleColor = ColorStateList.valueOf(
            Color.argb(60, Color.red(palette.primary), Color.green(palette.primary), Color.blue(palette.primary))
        )
        return RippleDrawable(rippleColor, bg, null)
    }

    private fun createWearListView(headerTitle: String, palette: TileColorPalette): ListView {
        val listView = ListView(this).apply {
            setBackgroundColor(Color.BLACK)
            divider = null
            dividerHeight = dp(6)
            clipToPadding = false
            setPadding(dp(14), dp(22), dp(14), dp(58))
            isVerticalScrollBarEnabled = true
            isScrollbarFadingEnabled = true
            overScrollMode = View.OVER_SCROLL_NEVER
            selector = ColorDrawable(Color.TRANSPARENT)
            isFocusable = true
            isFocusableInTouchMode = true
        }

        val header = TextView(this).apply {
            text = headerTitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(palette.primary)
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(12), dp(4), dp(12), dp(10))
        }
        listView.addHeaderView(header, null, false)
        return listView
    }

    private fun createSectionLabel(label: String, palette: TileColorPalette): TextView {
        return TextView(this).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(palette.onSurfaceVariant)
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(8), dp(8), dp(2))
        }
    }

    private sealed class HomeItem {
        data object SearchAction : HomeItem()
        data class SectionHeader(val title: String) : HomeItem()
        data class RecentAirport(val airport: Airport) : HomeItem()
        data object BrowseRegionsAction : HomeItem()
    }

    /**
     * Primary screen:
     * 1. Search by airport code or city (all 5,300+ international/commercial airports)
     * 2. Up to 10 most recently selected airports
     * 3. Browse curated regional hubs (retained alongside the WFF regional picker)
     */
    private fun showHomeScreen() {
        currentScreen = Screen.Home
        backCallback.isEnabled = false

        val palette = TileColorPalette.resolve(this)
        val currentAirport = AirportRepository.getSelectedAirport(this)
        val recents = AirportRepository.getRecentAirports(this)

        val items = ArrayList<HomeItem>()
        items.add(HomeItem.SearchAction)
        if (recents.isNotEmpty()) {
            items.add(HomeItem.SectionHeader("RECENT"))
            for (airport in recents) {
                items.add(HomeItem.RecentAirport(airport))
            }
        }
        items.add(HomeItem.SectionHeader("BROWSE"))
        items.add(HomeItem.BrowseRegionsAction)

        val listView = createWearListView("Airports", palette)
        listView.adapter = object : BaseAdapter() {
            override fun getCount(): Int = items.size
            override fun getItem(position: Int): HomeItem = items[position]
            override fun getItemId(position: Int): Long = position.toLong()
            override fun isEnabled(position: Int): Boolean = items[position] !is HomeItem.SectionHeader
            override fun getViewTypeCount(): Int = 3
            override fun getItemViewType(position: Int): Int = when (items[position]) {
                is HomeItem.SectionHeader -> 0
                is HomeItem.RecentAirport -> 1
                is HomeItem.SearchAction, is HomeItem.BrowseRegionsAction -> 2
            }

            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                return when (val item = items[position]) {
                    is HomeItem.SectionHeader -> {
                        val tv = (convertView as? TextView) ?: createSectionLabel(item.title, palette)
                        tv.text = item.title
                        tv.setTextColor(palette.onSurfaceVariant)
                        tv
                    }
                    is HomeItem.SearchAction -> {
                        bindActionPill(
                            convertView = convertView,
                            palette = palette,
                            titleText = "Search Airports",
                            subtitleText = "Code or city name",
                            emphasized = true
                        )
                    }
                    is HomeItem.BrowseRegionsAction -> {
                        bindActionPill(
                            convertView = convertView,
                            palette = palette,
                            titleText = "Browse by Region",
                            subtitleText = "Curated regional hubs",
                            emphasized = false
                        )
                    }
                    is HomeItem.RecentAirport -> {
                        bindAirportPill(
                            convertView = convertView,
                            palette = palette,
                            airport = item.airport,
                            isSelected = item.airport.code.equals(currentAirport.code, ignoreCase = true),
                            showAirportName = false
                        )
                    }
                }
            }
        }

        listView.setOnItemClickListener { _, _, position, _ ->
            val index = position - listView.headerViewsCount
            if (index !in items.indices) return@setOnItemClickListener
            when (val clicked = items[index]) {
                is HomeItem.SearchAction -> showSearchScreen()
                is HomeItem.BrowseRegionsAction -> showRegionPicker()
                is HomeItem.RecentAirport -> selectAirportAndFinish(clicked.airport)
                is HomeItem.SectionHeader -> Unit
            }
        }

        setContentView(listView)
        listView.requestFocus()
    }

    /**
     * Full-database search screen (IATA code, city, airport name, or country) using Wear OS
     * Gboard keyboard / built-in voice dictation.
     */
    private fun showSearchScreen() {
        currentScreen = Screen.Search
        backCallback.isEnabled = true

        val palette = TileColorPalette.resolve(this)
        val currentAirport = AirportRepository.getSelectedAirport(this)
        val recents = AirportRepository.getRecentAirports(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val searchInput = EditText(this).apply {
            hint = "Code or city"
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_SEARCH
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(palette.onSurface)
            setHintTextColor(palette.onSurfaceVariant)
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(20).toFloat()
                setColor(palette.surfaceContainerHigh)
                setStroke(dp(1), palette.primary)
            }
        }

        val inputHolder = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(20), dp(24), dp(6))
            addView(
                searchInput,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }

        val statusView = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(palette.onSurfaceVariant)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(6), dp(16), dp(6))
            text = "Search 5,300+ airports"
        }

        val resultsList = ListView(this).apply {
            setBackgroundColor(Color.BLACK)
            divider = null
            dividerHeight = dp(6)
            clipToPadding = false
            setPadding(dp(14), dp(4), dp(14), dp(58))
            isVerticalScrollBarEnabled = true
            isScrollbarFadingEnabled = true
            overScrollMode = View.OVER_SCROLL_NEVER
            selector = ColorDrawable(Color.TRANSPARENT)
        }

        var displayedAirports: List<Airport> = recents
        var showingSearchResults = false

        val adapter = object : BaseAdapter() {
            override fun getCount(): Int = displayedAirports.size
            override fun getItem(position: Int): Airport = displayedAirports[position]
            override fun getItemId(position: Int): Long = position.toLong()

            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val airport = displayedAirports[position]
                return bindAirportPill(
                    convertView = convertView,
                    palette = palette,
                    airport = airport,
                    isSelected = airport.code.equals(currentAirport.code, ignoreCase = true),
                    showAirportName = showingSearchResults
                )
            }
        }
        resultsList.adapter = adapter

        fun updateQuery(raw: String) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                showingSearchResults = false
                displayedAirports = recents
                statusView.text = "Type code (LHR) or city"
                statusView.visibility = View.VISIBLE
            } else {
                showingSearchResults = true
                displayedAirports = AirportRepository.searchAirports(this, trimmed, limit = 40)
                if (displayedAirports.isEmpty()) {
                    statusView.text = "No match for \"$trimmed\""
                    statusView.visibility = View.VISIBLE
                } else {
                    statusView.visibility = View.GONE
                }
            }
            adapter.notifyDataSetChanged()
            if (displayedAirports.isNotEmpty()) {
                resultsList.setSelection(0)
            }
        }

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                updateQuery(s?.toString().orEmpty())
            }
        })

        searchInput.setOnEditorActionListener { v, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                updateQuery(v.text?.toString().orEmpty())
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.hideSoftInputFromWindow(v.windowToken, 0)
                resultsList.requestFocus()
                true
            } else {
                false
            }
        }

        resultsList.setOnItemClickListener { _, _, position, _ ->
            if (position !in displayedAirports.indices) return@setOnItemClickListener
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(searchInput.windowToken, 0)
            selectAirportAndFinish(displayedAirports[position])
        }

        root.addView(inputHolder)
        root.addView(statusView)
        root.addView(
            resultsList,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        setContentView(root)

        // Focus search bar and summon Wear OS keyboard / voice input immediately
        searchInput.requestFocus()
        searchInput.post {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    private fun showRegionPicker() {
        currentScreen = Screen.Regions
        backCallback.isEnabled = true

        val palette = TileColorPalette.resolve(this)
        val currentAirport = AirportRepository.getSelectedAirport(this)
        val regions = AirportRepository.REGIONS
        val listView = createWearListView("GMT Region", palette)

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

                container.background = pillDrawable(palette, isActiveRegion)

                val title = container.findViewById<TextView>(android.R.id.text1)
                val subtitle = container.findViewById<TextView>(android.R.id.text2)

                title.text = region
                title.setTextColor(if (isActiveRegion) palette.onPrimaryContainer else palette.onSurface)

                if (isActiveRegion) {
                    subtitle.visibility = View.VISIBLE
                    subtitle.text = "${currentAirport.code} · ${currentAirport.city}"
                    subtitle.setTextColor(palette.primary)
                } else {
                    subtitle.visibility = View.GONE
                }

                return container
            }
        }

        listView.setOnItemClickListener { _, _, position, _ ->
            val index = position - listView.headerViewsCount
            if (index in regions.indices) {
                showAirportPickerForRegion(regions[index])
            }
        }

        setContentView(listView)
        listView.requestFocus()
    }

    private fun showAirportPickerForRegion(region: String) {
        currentScreen = Screen.RegionAirports(region)
        backCallback.isEnabled = true

        val palette = TileColorPalette.resolve(this)
        val airports = AirportRepository.getAirportsForRegion(region)
        val currentAirport = AirportRepository.getSelectedAirport(this)
        val listView = createWearListView(region, palette)

        listView.adapter = object : BaseAdapter() {
            override fun getCount(): Int = airports.size
            override fun getItem(position: Int): Airport = airports[position]
            override fun getItemId(position: Int): Long = position.toLong()

            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val item = airports[position]
                return bindAirportPill(
                    convertView = convertView,
                    palette = palette,
                    airport = item,
                    isSelected = item.code.equals(currentAirport.code, ignoreCase = true),
                    showAirportName = false
                )
            }
        }

        listView.setOnItemClickListener { _, _, position, _ ->
            val index = position - listView.headerViewsCount
            if (index !in airports.indices) return@setOnItemClickListener
            selectAirportAndFinish(airports[index])
        }

        setContentView(listView)

        val selectedIdx = airports.indexOfFirst { it.code.equals(currentAirport.code, ignoreCase = true) }
        if (selectedIdx > 0) {
            listView.setSelectionFromTop(selectedIdx + listView.headerViewsCount, dp(64))
        }
        listView.requestFocus()
    }

    private fun bindActionPill(
        convertView: View?,
        palette: TileColorPalette,
        titleText: String,
        subtitleText: String,
        emphasized: Boolean
    ): View {
        val container = (convertView as? LinearLayout) ?: LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            minimumHeight = dp(50)
            setPadding(dp(16), dp(10), dp(16), dp(10))

            addView(TextView(this@AirportPickerActivity).apply {
                id = android.R.id.text1
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            addView(TextView(this@AirportPickerActivity).apply {
                id = android.R.id.text2
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
        }

        container.background = pillDrawable(palette, highlighted = emphasized, accentBorder = emphasized)
        val title = container.findViewById<TextView>(android.R.id.text1)
        val subtitle = container.findViewById<TextView>(android.R.id.text2)
        title.text = titleText
        title.setTextColor(if (emphasized) palette.onPrimaryContainer else palette.onSurface)
        subtitle.text = subtitleText
        subtitle.setTextColor(if (emphasized) palette.primary else palette.onSurfaceVariant)
        return container
    }

    private fun bindAirportPill(
        convertView: View?,
        palette: TileColorPalette,
        airport: Airport,
        isSelected: Boolean,
        showAirportName: Boolean
    ): View {
        val container = (convertView as? LinearLayout) ?: LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(52)
            setPadding(dp(16), dp(10), dp(16), dp(10))

            addView(TextView(this@AirportPickerActivity).apply {
                id = android.R.id.text1
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            addView(TextView(this@AirportPickerActivity).apply {
                id = android.R.id.text2
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            addView(TextView(this@AirportPickerActivity).apply {
                id = android.R.id.summary
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
        }

        container.background = pillDrawable(palette, highlighted = isSelected)

        val title = container.findViewById<TextView>(android.R.id.text1)
        val subtitle = container.findViewById<TextView>(android.R.id.text2)
        val meta = container.findViewById<TextView>(android.R.id.summary)

        val prefix = if (isSelected) "✓ " else ""
        val utcOffset = AirportRepository.getUtcOffsetString(airport)
        val countryAndUtc = if (airport.country.isNotEmpty()) "${airport.country} · $utcOffset" else utcOffset

        title.text = "$prefix${airport.code} · ${airport.city}"
        title.setTextColor(if (isSelected) palette.onPrimaryContainer else palette.onSurface)

        if (showAirportName && airport.name.isNotEmpty() && !airport.name.equals(airport.city, ignoreCase = true)) {
            subtitle.text = airport.name
            subtitle.setTextColor(palette.onSurfaceVariant)
            meta.visibility = View.VISIBLE
            meta.text = countryAndUtc
            meta.setTextColor(if (isSelected) palette.primary else palette.tertiary)
        } else {
            subtitle.text = countryAndUtc
            subtitle.setTextColor(if (isSelected) palette.primary else palette.onSurfaceVariant)
            meta.visibility = View.GONE
        }

        return container
    }

    private fun selectAirportAndFinish(selected: Airport) {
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
}
