package com.solstice.gmt.tile

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material.CircularProgressIndicator
import androidx.wear.protolayout.material.ProgressIndicatorColors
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

        val dayFraction = ((solarTimes.sunsetMinutes - solarTimes.sunriseMinutes).toFloat() / 1440f).coerceIn(0.05f, 0.95f)

        // Two-Tone Bezel Colors: Indicator = Day Arc, Track = Night Arc
        val progressColors = ProgressIndicatorColors(
            argb(theme.dayColor),
            argb(theme.nightColor)
        )

        val sunriseStr = "${(solarTimes.sunriseMinutes / 60).toString().padStart(2, '0')}:${(solarTimes.sunriseMinutes % 60).toString().padStart(2, '0')}"
        val sunsetStr = "${(solarTimes.sunsetMinutes / 60).toString().padStart(2, '0')}:${(solarTimes.sunsetMinutes % 60).toString().padStart(2, '0')}"

        val layout = PrimaryLayout.Builder(deviceParameters)
            .setPrimaryLabelTextContent(
                Text.Builder(this, "${airport.code} • ${airport.city}")
                    .setTypography(Typography.TYPOGRAPHY_TITLE3)
                    .setColor(argb(theme.accentColor))
                    .build()
            )
            .setContent(
                LayoutElementBuilders.Box.Builder()
                    .addContent(
                        CircularProgressIndicator.Builder()
                            .setProgress(dayFraction)
                            .setCircularProgressIndicatorColors(progressColors)
                            .setStrokeWidth(12f)
                            .build()
                    )
                    .addContent(
                        LayoutElementBuilders.Column.Builder()
                            .addContent(
                                Text.Builder(this, solarTimes.localFormattedTime)
                                    .setTypography(Typography.TYPOGRAPHY_DISPLAY2)
                                    .setColor(argb(0xFFFFFFFF.toInt()))
                                    .build()
                            )
                            .addContent(
                                Text.Builder(this, "☀️ $sunriseStr   🌙 $sunsetStr")
                                    .setTypography(Typography.TYPOGRAPHY_CAPTION1)
                                    .setColor(argb(0xFFB8BEC6.toInt()))
                                    .build()
                            )
                            .build()
                    )
                    .setModifiers(
                        ModifiersBuilders.Modifiers.Builder()
                            .setClickable(openPickerClick)
                            .build()
                    )
                    .build()
            )
            .setSecondaryLabelTextContent(
                Text.Builder(this, "Tap to Select Airport")
                    .setTypography(Typography.TYPOGRAPHY_CAPTION2)
                    .setColor(argb(0xFF78808A.toInt()))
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
