package com.solstice.gmt.tile

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.degrees
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.DimensionBuilders.wrap
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.TypeBuilders
import androidx.wear.protolayout.expression.DynamicBuilders
import androidx.wear.protolayout.material3.MaterialScope
import androidx.wear.protolayout.material3.Typography
import androidx.wear.protolayout.material3.materialScope
import androidx.wear.protolayout.material3.text
import androidx.wear.protolayout.modifiers.clickable
import androidx.wear.protolayout.types.LayoutColor
import androidx.wear.protolayout.types.LayoutString
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.solstice.gmt.R
import com.solstice.gmt.data.AirportRepository
import com.solstice.gmt.data.SolarTimes
import com.solstice.gmt.ui.AirportPickerActivity
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

class AirportTileService : TileService() {

    companion object {
        private const val RES_TIME_POINTER_OUTLINE = "tile_time_pointer_outline"
        private const val RES_TIME_POINTER_FILL = "tile_time_pointer_fill"
        private const val RESOURCES_VERSION = "3"
        private const val BEZEL_OUTER_PAD_DP = 1f
        private const val BEZEL_THICKNESS_DP = 16f
        private const val TICK_MAJOR_DP = 7.5f
        private const val TICK_MINOR_DP = 5f
    }

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val now = Instant.now()
        val airport = AirportRepository.getSelectedAirport(this)
        val airportZone = ZoneId.of(airport.zoneId)
        val airportZdt = ZonedDateTime.ofInstant(now, airportZone)
        val airportOffsetSeconds = AirportRepository.getAirportZoneOffsetSeconds(airport, now)
        val airportTimeStr = AirportRepository.getAirportFormattedTime(airport, now)
        val relativeOffsetStr = AirportRepository.getWatchRelativeOffsetString(airport, now)
        val dayDelta = AirportRepository.getDayDeltaLabel(airport, now)
        val offsetText = if (dayDelta != null) "$relativeOffsetStr · $dayDelta" else relativeOffsetStr
        val utcOffsetStr = AirportRepository.getUtcOffsetString(airport, now)
        val isUtc = airport.code.equals("UTC", ignoreCase = true)
        val solarTimes = if (isUtc) null else AirportRepository.calculateSolarTimes(airport, now)
        val nextSolarEvent = AirportRepository.getNextSolarEvent(airport, now)
        val currentAirportMinutes = airportZdt.hour * 60 + airportZdt.minute
        val screenHeightDp = requestParams.deviceConfiguration.screenHeightDp

        val openPickerAction = ActionBuilders.LaunchAction.Builder()
            .setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(packageName)
                    .setClassName(AirportPickerActivity::class.java.name)
                    .build()
            )
            .build()
        val openPickerClick = clickable(
            action = openPickerAction,
            id = "open_airport_picker",
            minClickableWidth = 48f,
            minClickableHeight = 48f
        )
        val openPickerCityClick = clickable(
            action = openPickerAction,
            id = "open_airport_picker_city",
            minClickableWidth = 48f,
            minClickableHeight = 48f
        )

        // Dynamic live clock locked to the selected airport's timezone (never the watch's local time)
        val baseInstant = now.truncatedTo(ChronoUnit.DAYS)
            .minusSeconds(86400L)
            .minusSeconds(airportOffsetSeconds.toLong())
        val elapsedAtAirport = DynamicBuilders.DynamicInstant.withSecondsPrecision(baseInstant)
            .durationUntil(DynamicBuilders.DynamicInstant.platformTimeWithSecondsPrecision())
        val twoDigitFormatter = DynamicBuilders.DynamicInt32.IntFormatter.Builder()
            .setMinIntegerDigits(2)
            .build()
        val dynamicAirportTime = elapsedAtAirport.hoursPart.format(twoDigitFormatter)
            .concat(DynamicBuilders.DynamicString.constant(":"))
            .concat(elapsedAtAirport.minutesPart.format(twoDigitFormatter))

        val airportTimeConstraint = TypeBuilders.StringLayoutConstraint.Builder("00:00")
            .setAlignment(LayoutElementBuilders.TEXT_ALIGN_CENTER)
            .build()
        val airportTimeLayoutString = LayoutString(
            staticValue = airportTimeStr,
            dynamicValue = dynamicAirportTime,
            layoutConstraint = airportTimeConstraint
        )

        val rootElement = materialScope(
            context = this,
            deviceConfiguration = requestParams.deviceConfiguration,
            allowDynamicTheme = true,
            defaultColorScheme = TileColorPalette.defaultMaterial3ColorScheme()
        ) {
            LayoutElementBuilders.Box.Builder()
                .setWidth(expand())
                .setHeight(expand())
                .addContent(
                    buildSolarBezelOverlay(
                        solarTimes = solarTimes,
                        currentMinutes = currentAirportMinutes
                    )
                )
                .addContent(
                    buildInnerDialContent(
                        airportCode = airport.code,
                        cityName = airport.city,
                        utcOffset = utcOffsetStr,
                        airportTime = airportTimeLayoutString,
                        offsetText = offsetText,
                        screenHeightDp = screenHeightDp,
                        onAirportClick = openPickerClick,
                        onCityClick = openPickerCityClick
                    )
                )
                .build()
        }

        val timeline = TimelineBuilders.Timeline.Builder()
            .addTimelineEntry(
                TimelineBuilders.TimelineEntry.Builder()
                    .setLayout(
                        LayoutElementBuilders.Layout.Builder()
                            .setRoot(rootElement)
                            .build()
                    )
                    .build()
            )
            .build()

        // Refresh periodically (10 min keeps the 24h triangle pointer within ~2.5°),
        // or sooner at the next sunrise/sunset, DST transition, or local/destination midnight.
        val defaultRefreshMs = 10L * 60L * 1000L
        val nextAirportTransitionMs = airportZone.rules.nextTransition(now)?.instant
            ?.let { it.toEpochMilli() - now.toEpochMilli() }
        val nextSystemTransitionMs = ZoneId.systemDefault().rules.nextTransition(now)?.instant
            ?.let { it.toEpochMilli() - now.toEpochMilli() }
        val nextSolarEventMs = nextSolarEvent?.eventInstant
            ?.let { (it.toEpochMilli() - now.toEpochMilli()) + 60_000L }
        val nextAirportMidnightMs = AirportRepository.millisUntilNextMidnight(airportZone, now)
        val nextLocalMidnightMs = AirportRepository.millisUntilNextMidnight(ZoneId.systemDefault(), now)
        val freshnessMs = listOfNotNull(
            defaultRefreshMs,
            nextAirportTransitionMs,
            nextSystemTransitionMs,
            nextSolarEventMs,
            nextAirportMidnightMs,
            nextLocalMidnightMs
        )
            .min()
            .coerceAtLeast(60_000L)

        val tile = TileBuilders.Tile.Builder()
            .setResourcesVersion(RESOURCES_VERSION)
            .setFreshnessIntervalMillis(freshnessMs)
            .setTileTimeline(timeline)
            .build()

        return Futures.immediateFuture(tile)
    }

    /**
     * Inner dial layout sitting cleanly inside the 16dp 24-hour bezel ring with the destination
     * time anchored dead-center vertically and horizontally:
     * - Top: Airport code pill button (`primaryContainer`) + UTC offset (`UTC+1`) below it
     * - Dead center: Hero live 24h clock
     * - Bottom: City name pill button (`tertiaryContainer`) + plain relative offset (`MST +8H`) below it
     */
    private fun MaterialScope.buildInnerDialContent(
        airportCode: String,
        cityName: String,
        utcOffset: String,
        airportTime: LayoutString,
        offsetText: String,
        screenHeightDp: Int,
        onAirportClick: ModifiersBuilders.Clickable,
        onCityClick: ModifiersBuilders.Clickable
    ): LayoutElementBuilders.LayoutElement {
        val airportButton = LayoutElementBuilders.Box.Builder()
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setClickable(onAirportClick)
                    .setSemantics(
                        ModifiersBuilders.Semantics.Builder()
                            .setContentDescription("Change airport, currently $cityName $airportCode")
                            .setRole(ModifiersBuilders.SEMANTICS_ROLE_BUTTON)
                            .build()
                    )
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(colorScheme.primaryContainer.prop)
                            .setCorner(
                                ModifiersBuilders.Corner.Builder()
                                    .setRadius(dp(16f))
                                    .build()
                            )
                            .build()
                    )
                    .setBorder(
                        ModifiersBuilders.Border.Builder()
                            .setWidth(dp(1f))
                            .setColor(colorScheme.outlineVariant.prop)
                            .build()
                    )
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setStart(dp(14f))
                            .setEnd(dp(14f))
                            .setTop(dp(4f))
                            .setBottom(dp(4f))
                            .build()
                    )
                    .build()
            )
            .addContent(
                text(
                    text = LayoutString(airportCode),
                    typography = Typography.LABEL_MEDIUM,
                    color = colorScheme.onPrimaryContainer,
                    scalable = false,
                    maxLines = 1
                )
            )
            .build()

        val topHeader = LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_TOP)
            .addContent(
                LayoutElementBuilders.Column.Builder()
                    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                    .addContent(airportButton)
                    .addContent(
                        LayoutElementBuilders.Spacer.Builder()
                            .setHeight(dp(3f))
                            .build()
                    )
                    .addContent(
                        text(
                            text = LayoutString(utcOffset),
                            typography = Typography.LABEL_SMALL,
                            color = colorScheme.tertiary,
                            scalable = false,
                            maxLines = 1
                        )
                    )
                    .build()
            )
            .build()

        val clockTypography = if (screenHeightDp >= 210) {
            Typography.NUMERAL_LARGE
        } else {
            Typography.NUMERAL_MEDIUM
        }

        val centeredClock = LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .addContent(
                text(
                    text = airportTime,
                    typography = clockTypography,
                    color = colorScheme.onSurface,
                    scalable = false,
                    maxLines = 1
                )
            )
            .build()

        val cityButton = LayoutElementBuilders.Box.Builder()
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setClickable(onCityClick)
                    .setSemantics(
                        ModifiersBuilders.Semantics.Builder()
                            .setContentDescription("Change airport, currently $cityName $airportCode")
                            .setRole(ModifiersBuilders.SEMANTICS_ROLE_BUTTON)
                            .build()
                    )
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(colorScheme.tertiaryContainer.prop)
                            .setCorner(
                                ModifiersBuilders.Corner.Builder()
                                    .setRadius(dp(16f))
                                    .build()
                            )
                            .build()
                    )
                    .setBorder(
                        ModifiersBuilders.Border.Builder()
                            .setWidth(dp(1f))
                            .setColor(colorScheme.outlineVariant.prop)
                            .build()
                    )
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setStart(dp(12f))
                            .setEnd(dp(12f))
                            .setTop(dp(4f))
                            .setBottom(dp(4f))
                            .build()
                    )
                    .build()
            )
            .addContent(
                text(
                    text = LayoutString(cityName),
                    typography = Typography.LABEL_MEDIUM,
                    color = colorScheme.onTertiaryContainer,
                    scalable = false,
                    maxLines = 1,
                    overflow = LayoutElementBuilders.TEXT_OVERFLOW_ELLIPSIZE
                )
            )
            .build()

        val bottomFooter = LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_BOTTOM)
            .addContent(
                LayoutElementBuilders.Column.Builder()
                    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                    .addContent(cityButton)
                    .addContent(
                        LayoutElementBuilders.Spacer.Builder()
                            .setHeight(dp(3f))
                            .build()
                    )
                    .addContent(
                        text(
                            text = LayoutString(offsetText),
                            typography = Typography.LABEL_SMALL,
                            color = colorScheme.secondary,
                            scalable = false,
                            maxLines = 1,
                            overflow = LayoutElementBuilders.TEXT_OVERFLOW_ELLIPSIZE
                        )
                    )
                    .build()
            )
            .build()

        return LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setTop(dp(25f))
                            .setBottom(dp(25f))
                            .setStart(dp(24f))
                            .setEnd(dp(24f))
                            .build()
                    )
                    .build()
            )
            .addContent(topHeader)
            .addContent(centeredClock)
            .addContent(bottomFooter)
            .build()
    }

    /**
     * Watch-face-style 16dp two-tone 24-hour bezel around the full tile perimeter:
     * - 24 (midnight) at 12 o'clock, 6 at 3 o'clock, 12 (noon) at 6 o'clock, 18 at 9 o'clock.
     * - Radial hour ticks inside the band for every non-numbered hour (1–5, 7–11, 13–17, 19–23),
     *   with emphasized ticks at the 3-hour landmarks (3, 9, 15, 21).
     * - Dark (night) band: [colorScheme.secondaryContainer] (Maritime Navy #1C2A39 in fallback)
     * - Bright (day) band: [colorScheme.primary] (Watermelon #E64C4C in fallback)
     * - Automatic day/night contrast for both numerals and ticks.
     * - Outward-pointing GMT triangle pointer rotated to the exact current destination time.
     */
    private fun MaterialScope.buildSolarBezelOverlay(
        solarTimes: SolarTimes?,
        currentMinutes: Int
    ): LayoutElementBuilders.LayoutElement {
        val sunriseMin = solarTimes?.sunriseMinutes ?: 360   // 06:00 default for UTC
        val sunsetMin = solarTimes?.sunsetMinutes ?: 1080    // 18:00 default for UTC

        val sunriseDeg = (sunriseMin / 1440f) * 360f
        val sunsetDeg = (sunsetMin / 1440f) * 360f
        val daySweepDeg = ((sunsetDeg - sunriseDeg) + 360f) % 360f
        val nowDeg = (currentMinutes / 1440f) * 360f

        fun isOnBrightBand(minuteOfDay: Int): Boolean {
            return if (sunriseMin <= sunsetMin) {
                minuteOfDay in sunriseMin..sunsetMin
            } else {
                minuteOfDay >= sunriseMin || minuteOfDay <= sunsetMin
            }
        }

        fun numeralColor(minuteOfDay: Int): LayoutColor {
            return if (isOnBrightBand(minuteOfDay)) colorScheme.onPrimary else colorScheme.onSecondaryContainer
        }

        fun tickColorArgb(minuteOfDay: Int): Int {
            val base = if (isOnBrightBand(minuteOfDay)) {
                colorScheme.onPrimary.staticArgb
            } else {
                colorScheme.onSecondaryContainer.staticArgb
            }
            val alpha = if (isOnBrightBand(minuteOfDay)) 0.72f else 0.65f
            return withAlpha(base, alpha)
        }

        val darkNightBand = LayoutElementBuilders.Arc.Builder()
            .setAnchorAngle(degrees(0f))
            .setAnchorType(LayoutElementBuilders.ARC_ANCHOR_START)
            .addContent(
                LayoutElementBuilders.ArcLine.Builder()
                    .setLength(degrees(360f))
                    .setThickness(dp(BEZEL_THICKNESS_DP))
                    .setColor(colorScheme.secondaryContainer.prop)
                    .build()
            )
            .build()

        val brightDayBand = LayoutElementBuilders.Arc.Builder()
            .setAnchorAngle(degrees(sunriseDeg))
            .setAnchorType(LayoutElementBuilders.ARC_ANCHOR_START)
            .addContent(
                LayoutElementBuilders.ArcLine.Builder()
                    .setLength(degrees(daySweepDeg.coerceIn(6f, 354f)))
                    .setThickness(dp(BEZEL_THICKNESS_DP))
                    .setColor(colorScheme.primary.prop)
                    .setStrokeCap(LayoutElementBuilders.STROKE_CAP_BUTT)
                    .build()
            )
            .build()

        // Single Arc drawing all 20 non-numbered hour ticks radially centered inside the 16dp band
        val tickArcBuilder = LayoutElementBuilders.Arc.Builder()
            .setAnchorAngle(degrees(0f))
            .setAnchorType(LayoutElementBuilders.ARC_ANCHOR_START)
            .setVerticalAlign(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)

        var cursorDeg = 0f
        for (hour in 1..23) {
            if (hour % 6 == 0) continue // 6, 12, 18 have numerals
            val isThreeHour = hour % 3 == 0
            val tickWidthDeg = if (isThreeHour) 1.25f else 0.95f
            val tickHeightDp = if (isThreeHour) TICK_MAJOR_DP else TICK_MINOR_DP
            val tickStartDeg = hour * 15f - tickWidthDeg / 2f
            val gapDeg = tickStartDeg - cursorDeg
            if (gapDeg > 0f) {
                tickArcBuilder.addContent(
                    LayoutElementBuilders.ArcSpacer.Builder()
                        .setLength(degrees(gapDeg))
                        .build()
                )
            }
            tickArcBuilder.addContent(
                LayoutElementBuilders.ArcLine.Builder()
                    .setLength(degrees(tickWidthDeg))
                    .setThickness(dp(tickHeightDp))
                    .setColor(argb(tickColorArgb(hour * 60)))
                    .setStrokeCap(LayoutElementBuilders.STROKE_CAP_BUTT)
                    .build()
            )
            cursorDeg = tickStartDeg + tickWidthDeg
        }

        val ticksOverlay = LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setAll(dp(BEZEL_OUTER_PAD_DP + (BEZEL_THICKNESS_DP - TICK_MAJOR_DP) / 2f))
                            .build()
                    )
                    .build()
            )
            .addContent(tickArcBuilder.build())
            .build()

        // Subtle inner bezel hairline separating the colored ring from the black dial
        val innerHairline = LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setAll(dp(BEZEL_OUTER_PAD_DP + BEZEL_THICKNESS_DP))
                            .build()
                    )
                    .build()
            )
            .addContent(
                LayoutElementBuilders.Arc.Builder()
                    .setAnchorAngle(degrees(0f))
                    .setAnchorType(LayoutElementBuilders.ARC_ANCHOR_START)
                    .addContent(
                        LayoutElementBuilders.ArcLine.Builder()
                            .setLength(degrees(360f))
                            .setThickness(dp(1f))
                            .setColor(colorScheme.outlineVariant.prop)
                            .build()
                    )
                    .build()
            )
            .build()

        val bandsBox = LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setAll(dp(BEZEL_OUTER_PAD_DP))
                            .build()
                    )
                    .build()
            )
            .addContent(darkNightBand)
            .addContent(brightDayBand)
            // 24 at 12 o'clock (top)
            .addContent(
                cardinalNumeralSlot(
                    label = "24",
                    color = numeralColor(0),
                    horizontalAlign = LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER,
                    verticalAlign = LayoutElementBuilders.VERTICAL_ALIGN_TOP,
                    slotWidth = wrap(),
                    slotHeight = dp(BEZEL_THICKNESS_DP)
                )
            )
            // 6 at 3 o'clock (right)
            .addContent(
                cardinalNumeralSlot(
                    label = "6",
                    color = numeralColor(360),
                    horizontalAlign = LayoutElementBuilders.HORIZONTAL_ALIGN_END,
                    verticalAlign = LayoutElementBuilders.VERTICAL_ALIGN_CENTER,
                    slotWidth = dp(BEZEL_THICKNESS_DP),
                    slotHeight = wrap()
                )
            )
            // 12 at 6 o'clock (bottom)
            .addContent(
                cardinalNumeralSlot(
                    label = "12",
                    color = numeralColor(720),
                    horizontalAlign = LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER,
                    verticalAlign = LayoutElementBuilders.VERTICAL_ALIGN_BOTTOM,
                    slotWidth = wrap(),
                    slotHeight = dp(BEZEL_THICKNESS_DP)
                )
            )
            // 18 at 9 o'clock (left)
            .addContent(
                cardinalNumeralSlot(
                    label = "18",
                    color = numeralColor(1080),
                    horizontalAlign = LayoutElementBuilders.HORIZONTAL_ALIGN_START,
                    verticalAlign = LayoutElementBuilders.VERTICAL_ALIGN_CENTER,
                    slotWidth = dp(BEZEL_THICKNESS_DP),
                    slotHeight = wrap()
                )
            )
            .build()

        // Pointed outward-facing GMT triangle marker rotated to the destination's exact 24h angle.
        // Uses a fixed obsidian outline layer underneath a fill layer tinted to colorScheme.onSurface
        // so the pointer harmonizes with the active watch theme while keeping crisp edge contrast.
        @Suppress("DEPRECATION")
        val pointerOutline = LayoutElementBuilders.Image.Builder()
            .setResourceId(RES_TIME_POINTER_OUTLINE)
            .setWidth(dp(14f))
            .setHeight(dp(11f))
            .setContentScaleMode(LayoutElementBuilders.CONTENT_SCALE_MODE_FIT)
            .build()

        @Suppress("DEPRECATION")
        val pointerFill = LayoutElementBuilders.Image.Builder()
            .setResourceId(RES_TIME_POINTER_FILL)
            .setWidth(dp(14f))
            .setHeight(dp(11f))
            .setContentScaleMode(LayoutElementBuilders.CONTENT_SCALE_MODE_FIT)
            .setColorFilter(
                LayoutElementBuilders.ColorFilter.Builder()
                    .setTint(colorScheme.onSurface.prop)
                    .build()
            )
            .build()

        val pointerStack = LayoutElementBuilders.Box.Builder()
            .setWidth(dp(14f))
            .setHeight(dp(11f))
            .addContent(pointerOutline)
            .addContent(pointerFill)
            .build()

        val pointerOverlay = LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setAll(dp(12f))
                            .build()
                    )
                    .build()
            )
            .addContent(
                LayoutElementBuilders.Arc.Builder()
                    .setAnchorAngle(degrees(nowDeg))
                    .setAnchorType(LayoutElementBuilders.ARC_ANCHOR_CENTER)
                    .addContent(
                        LayoutElementBuilders.ArcAdapter.Builder()
                            .setRotateContents(true)
                            .setContent(pointerStack)
                            .build()
                    )
                    .build()
            )
            .build()

        return LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .addContent(bandsBox)
            .addContent(ticksOverlay)
            .addContent(innerHairline)
            .addContent(pointerOverlay)
            .build()
    }

    private fun withAlpha(colorArgb: Int, alphaFraction: Float): Int {
        val alpha = (alphaFraction.coerceIn(0f, 1f) * 255f).toInt()
        return (alpha shl 24) or (colorArgb and 0x00FFFFFF)
    }

    private fun cardinalNumeralSlot(
        label: String,
        color: LayoutColor,
        horizontalAlign: Int,
        verticalAlign: Int,
        slotWidth: androidx.wear.protolayout.DimensionBuilders.ContainerDimension,
        slotHeight: androidx.wear.protolayout.DimensionBuilders.ContainerDimension
    ): LayoutElementBuilders.LayoutElement {
        val numeralText = LayoutElementBuilders.Text.Builder()
            .setText(label)
            .setMaxLines(1)
            .setFontStyle(
                LayoutElementBuilders.FontStyle.Builder()
                    .setSize(sp(10.5f))
                    .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                    .setColor(color.prop)
                    .build()
            )
            .build()

        val centeredCell = LayoutElementBuilders.Box.Builder()
            .setWidth(slotWidth)
            .setHeight(slotHeight)
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .addContent(numeralText)
            .build()

        return LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setHorizontalAlignment(horizontalAlign)
            .setVerticalAlignment(verticalAlign)
            .addContent(centeredCell)
            .build()
    }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest
    ): ListenableFuture<ResourceBuilders.Resources> {
        val resources = ResourceBuilders.Resources.Builder()
            .setVersion(RESOURCES_VERSION)
            .addIdToImageMapping(
                RES_TIME_POINTER_OUTLINE,
                ResourceBuilders.ImageResource.Builder()
                    .setAndroidResourceByResId(
                        ResourceBuilders.AndroidImageResourceByResId.Builder()
                            .setResourceId(R.drawable.ic_tile_time_pointer_outline)
                            .build()
                    )
                    .build()
            )
            .addIdToImageMapping(
                RES_TIME_POINTER_FILL,
                ResourceBuilders.ImageResource.Builder()
                    .setAndroidResourceByResId(
                        ResourceBuilders.AndroidImageResourceByResId.Builder()
                            .setResourceId(R.drawable.ic_tile_time_pointer_fill)
                            .build()
                    )
                    .build()
            )
            .build()
        return Futures.immediateFuture(resources)
    }
}
