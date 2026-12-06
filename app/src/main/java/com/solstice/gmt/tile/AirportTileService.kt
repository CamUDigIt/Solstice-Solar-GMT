package com.solstice.gmt.tile

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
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

class AirportTileService : TileService() {

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val airport = AirportRepository.getSelectedAirport(this)
        val solarTimes = AirportRepository.calculateSolarTimes(airport)
        val relativeOffsetStr = AirportRepository.getWatchRelativeOffsetString(airport)
        val utcOffsetStr = AirportRepository.getUtcOffsetString(airport)
        val theme = AirportRepository.getSelectedTheme(this)

        val deviceConfig = requestParams.deviceParameters
        val screenWidth = deviceConfig?.screenWidthDp ?: 225
        val screenHeight = deviceConfig?.screenHeightDp ?: 225
        val screenDensity = deviceConfig?.screenDensity ?: 1.0f
        val screenShape = deviceConfig?.screenShape ?: DeviceParametersBuilders.SCREEN_SHAPE_ROUND

        val deviceParameters = DeviceParametersBuilders.DeviceParameters.Builder()
            .setScreenWidthDp(screenWidth)
            .setScreenHeightDp(screenHeight)
            .setScreenDensity(screenDensity)
            .setScreenShape(screenShape)
            .build()

        val openPickerClick = ModifiersBuilders.Clickable.Builder()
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

        val headerColumn = LayoutElementBuilders.Column.Builder()
            .addContent(
                Text.Builder(this, "${airport.code} • ${airport.city}")
                    .setTypography(Typography.TYPOGRAPHY_TITLE3)
                    .setColor(argb(systemAccentColor))
                    .build()
            )
            .addContent(
                Text.Builder(this, "${airport.country} • $utcOffsetStr")
                    .setTypography(Typography.TYPOGRAPHY_TITLE3)
                    .setColor(argb(0xFFB8BEC6.toInt()))
                    .build()
            )
            .build()

        val layout = PrimaryLayout.Builder(deviceParameters)
            .setPrimaryLabelTextContent(headerColumn)
            .setContent(
                LayoutElementBuilders.Column.Builder()
                    .addContent(
                        Text.Builder(this, solarTimes.localFormattedTime)
                            .setTypography(Typography.TYPOGRAPHY_TITLE1)
                            .setColor(argb(0xFFFFFFFF.toInt()))
                            .build()
                    )
                    .addContent(
                        Text.Builder(this, relativeOffsetStr)
                            .setTypography(Typography.TYPOGRAPHY_TITLE3)
                            .setColor(argb(systemAccentColor))
                            .build()
                    )
                    .setModifiers(
                        ModifiersBuilders.Modifiers.Builder()
                            .setClickable(openPickerClick)
                            .build()
                    )
                    .build()
            )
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

        val tile = TileBuilders.Tile.Builder()
            .setResourcesVersion("1")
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
