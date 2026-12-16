package com.solstice.gmt.tile

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.TypeBuilders
import androidx.wear.protolayout.expression.DynamicBuilders
import androidx.wear.protolayout.material.ChipColors
import androidx.wear.protolayout.material.CompactChip
import androidx.wear.protolayout.material.Text
import androidx.wear.protolayout.material.Typography
import androidx.wear.protolayout.material.layouts.PrimaryLayout
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.solstice.gmt.data.AirportRepository
import com.solstice.gmt.ui.AirportPickerActivity
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

class AirportTileService : TileService() {

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val now = Instant.now()
        val airport = AirportRepository.getSelectedAirport(this)
        val airportZone = ZoneId.of(airport.zoneId)
        val airportOffsetSeconds = AirportRepository.getAirportZoneOffsetSeconds(airport, now)
        val airportTimeStr = AirportRepository.getAirportFormattedTime(airport, now)
        val relativeOffsetStr = AirportRepository.getWatchRelativeOffsetString(airport, now)
        val utcOffsetStr = AirportRepository.getUtcOffsetString(airport, now)
        val nextSolarEvent = AirportRepository.getNextSolarEvent(airport, now)
        val theme = AirportRepository.getSelectedTheme(this)

        val deviceConfig = requestParams.deviceConfiguration
        val deviceParameters = DeviceParametersBuilders.DeviceParameters.Builder()
            .setScreenWidthDp(deviceConfig.screenWidthDp)
            .setScreenHeightDp(deviceConfig.screenHeightDp)
            .setScreenDensity(deviceConfig.screenDensity)
            .setScreenShape(deviceConfig.screenShape)
            .build()

        val openPickerClick = ModifiersBuilders.Clickable.Builder()
            .setId("open_airport_picker")
            .setOnClick(
                ActionBuilders.LaunchAction.Builder()
                    .setAndroidActivity(
                        ActionBuilders.AndroidActivity.Builder()
                            .setPackageName(packageName)
                            .setClassName(AirportPickerActivity::class.java.name)
                            .build()
                    )
                    .build()
            )
            .build()

        val systemAccentColor = try {
            val resId = this.resources.getIdentifier("system_accent1_200", "color", "android")
            if (resId != 0) androidx.core.content.ContextCompat.getColor(this, resId) else theme.accentColor
        } catch (_: Exception) {
            theme.accentColor
        }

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

        val airportTimeProp = TypeBuilders.StringProp.Builder(airportTimeStr)
            .setDynamicValue(dynamicAirportTime)
            .build()
        val airportTimeConstraint = TypeBuilders.StringLayoutConstraint.Builder("00:00")
            .setAlignment(LayoutElementBuilders.TEXT_ALIGN_CENTER)
            .build()

        val subtitleText = if (airport.country.isNotEmpty()) {
            "${airport.country} · $utcOffsetStr"
        } else {
            utcOffsetStr
        }

        val headerColumn = LayoutElementBuilders.Column.Builder()
            .addContent(
                Text.Builder(this, "${airport.code} · ${airport.city}")
                    .setTypography(Typography.TYPOGRAPHY_TITLE3)
                    .setColor(argb(systemAccentColor))
                    .setMaxLines(1)
                    .setOverflow(LayoutElementBuilders.TEXT_OVERFLOW_ELLIPSIZE)
                    .build()
            )
            .addContent(
                Text.Builder(this, subtitleText)
                    .setTypography(Typography.TYPOGRAPHY_CAPTION1)
                    .setColor(argb(0xFFB8BEC6.toInt()))
                    .setMaxLines(1)
                    .setOverflow(LayoutElementBuilders.TEXT_OVERFLOW_ELLIPSIZE)
                    .build()
            )
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setClickable(openPickerClick)
                    .build()
            )
            .build()

        val actionChip = CompactChip.Builder(this, "Change", openPickerClick, deviceParameters)
            .setChipColors(
                ChipColors(
                    argb(systemAccentColor),
                    argb(0xFF0B131E.toInt())
                )
            )
            .build()

        val centerColumnBuilder = LayoutElementBuilders.Column.Builder()
            .addContent(
                Text.Builder(this, airportTimeProp, airportTimeConstraint)
                    .setTypography(Typography.TYPOGRAPHY_DISPLAY2)
                    .setColor(argb(0xFFFFFFFF.toInt()))
                    .build()
            )
            .addContent(
                Text.Builder(this, relativeOffsetStr)
                    .setTypography(Typography.TYPOGRAPHY_BODY1)
                    .setColor(argb(systemAccentColor))
                    .setMaxLines(1)
                    .build()
            )

        if (nextSolarEvent != null) {
            centerColumnBuilder.addContent(
                Text.Builder(this, "${nextSolarEvent.label} ${nextSolarEvent.formattedTime}")
                    .setTypography(Typography.TYPOGRAPHY_CAPTION1)
                    .setColor(argb(0xFFB8BEC6.toInt()))
                    .setMaxLines(1)
                    .build()
            )
        }

        val centerColumn = centerColumnBuilder
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setClickable(openPickerClick)
                    .build()
            )
            .build()

        val layout = PrimaryLayout.Builder(deviceParameters)
            .setPrimaryLabelTextContent(headerColumn)
            .setContent(centerColumn)
            .setPrimaryChipContent(actionChip)
            .build()

        val timeline = TimelineBuilders.Timeline.Builder()
            .addTimelineEntry(
                TimelineBuilders.TimelineEntry.Builder()
                    .setLayout(
                        LayoutElementBuilders.Layout.Builder()
                            .setRoot(layout)
                            .build()
                    )
                    .build()
            )
            .build()

        // Refresh periodically (or sooner at the next sunrise/sunset or DST transition)
        val defaultRefreshMs = 30L * 60L * 1000L
        val nextAirportTransitionMs = airportZone.rules.nextTransition(now)?.instant
            ?.let { it.toEpochMilli() - now.toEpochMilli() }
        val nextSystemTransitionMs = ZoneId.systemDefault().rules.nextTransition(now)?.instant
            ?.let { it.toEpochMilli() - now.toEpochMilli() }
        val nextSolarEventMs = nextSolarEvent?.eventInstant
            ?.let { (it.toEpochMilli() - now.toEpochMilli()) + 60_000L }
        val freshnessMs = listOfNotNull(
            defaultRefreshMs,
            nextAirportTransitionMs,
            nextSystemTransitionMs,
            nextSolarEventMs
        )
            .min()
            .coerceAtLeast(60_000L)

        val tile = TileBuilders.Tile.Builder()
            .setResourcesVersion("1")
            .setFreshnessIntervalMillis(freshnessMs)
            .setTileTimeline(timeline)
            .build()

        return Futures.immediateFuture(tile)
    }

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> {
        val resources = ResourceBuilders.Resources.Builder()
            .setVersion("1")
            .build()
        return Futures.immediateFuture(resources)
    }
}
