package com.solstice.gmt.complication

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.icu.util.TimeZone
import android.text.format.DateFormat
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.data.TimeFormatComplicationText
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceService
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import com.solstice.gmt.R
import com.solstice.gmt.data.AirportRepository
import com.solstice.gmt.ui.AirportPickerActivity

class AirportComplicationService : ComplicationDataSourceService() {

    private fun complicationIcon(): MonochromaticImage {
        return MonochromaticImage.Builder(
            Icon.createWithResource(this, R.drawable.ic_tile_gmt)
        ).build()
    }

    private fun timeFormatPattern(): String {
        return if (DateFormat.is24HourFormat(this)) "HH:mm" else "h:mm a"
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        val tapIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, AirportPickerActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val previewTime = if (DateFormat.is24HourFormat(this)) "14:32" else "2:32 PM"
        val icon = complicationIcon()
        return when (type) {
            ComplicationType.SHORT_TEXT -> {
                ShortTextComplicationData.Builder(
                    text = PlainComplicationText.Builder(previewTime).build(),
                    contentDescription = PlainComplicationText.Builder("Selected Airport Time").build()
                )
                    .setTitle(PlainComplicationText.Builder("DEN").build())
                    .setMonochromaticImage(icon)
                    .setTapAction(tapIntent)
                    .build()
            }
            ComplicationType.LONG_TEXT -> {
                LongTextComplicationData.Builder(
                    text = PlainComplicationText.Builder(previewTime).build(),
                    contentDescription = PlainComplicationText.Builder("Selected Airport Time").build()
                )
                    .setTitle(PlainComplicationText.Builder("DEN · Denver").build())
                    .setMonochromaticImage(icon)
                    .setTapAction(tapIntent)
                    .build()
            }
            else -> null
        }
    }

    override fun onComplicationRequest(
        request: ComplicationRequest,
        listener: ComplicationRequestListener
    ) {
        val airport = AirportRepository.getSelectedAirport(this)
        val liveAirportTime = TimeFormatComplicationText.Builder(timeFormatPattern())
            .setTimeZone(TimeZone.getTimeZone(airport.zoneId))
            .build()
        val icon = complicationIcon()

        val tapIntent = PendingIntent.getActivity(
            this,
            request.complicationInstanceId,
            Intent(this, AirportPickerActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val complicationData = when (request.complicationType) {
            ComplicationType.SHORT_TEXT -> {
                ShortTextComplicationData.Builder(
                    text = liveAirportTime,
                    contentDescription = PlainComplicationText.Builder("${airport.name} Time").build()
                )
                    .setTitle(PlainComplicationText.Builder(airport.code).build())
                    .setMonochromaticImage(icon)
                    .setTapAction(tapIntent)
                    .build()
            }
            ComplicationType.LONG_TEXT -> {
                LongTextComplicationData.Builder(
                    text = liveAirportTime,
                    contentDescription = PlainComplicationText.Builder("${airport.name} Time").build()
                )
                    .setTitle(PlainComplicationText.Builder("${airport.code} · ${airport.city}").build())
                    .setMonochromaticImage(icon)
                    .setTapAction(tapIntent)
                    .build()
            }
            else -> null
        }

        listener.onComplicationData(complicationData)
    }
}
