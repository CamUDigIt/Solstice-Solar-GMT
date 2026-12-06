package com.solstice.gmt.complication

import android.app.PendingIntent
import android.content.Intent
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceService
import com.solstice.gmt.data.AirportRepository
import com.solstice.gmt.ui.AirportPickerActivity

class AirportComplicationService : ComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        val tapIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, AirportPickerActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return when (type) {
            ComplicationType.SHORT_TEXT -> {
                ShortTextComplicationData.Builder(
                    text = PlainComplicationText.Builder("14:32").build(),
                    contentDescription = PlainComplicationText.Builder("London Heathrow Time").build()
                )
                    .setTitle(PlainComplicationText.Builder("LHR").build())
                    .setTapAction(tapIntent)
                    .build()
            }
            ComplicationType.LONG_TEXT -> {
                LongTextComplicationData.Builder(
                    text = PlainComplicationText.Builder("LHR London • 14:32").build(),
                    contentDescription = PlainComplicationText.Builder("London Heathrow Time").build()
                )
                    .setTitle(PlainComplicationText.Builder("Heathrow").build())
                    .setTapAction(tapIntent)
                    .build()
            }
            ComplicationType.RANGED_VALUE -> {
                RangedValueComplicationData.Builder(
                    value = 14.5f,
                    min = 0f,
                    max = 24f,
                    contentDescription = PlainComplicationText.Builder("London Heathrow 14:30").build()
                )
                    .setText(PlainComplicationText.Builder("14:32").build())
                    .setTitle(PlainComplicationText.Builder("LHR").build())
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
        val solarTimes = AirportRepository.calculateSolarTimes(airport)

        val tapIntent = PendingIntent.getActivity(
            this,
            request.complicationInstanceId,
            Intent(this, AirportPickerActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val complicationData = when (request.complicationType) {
            ComplicationType.SHORT_TEXT -> {
                ShortTextComplicationData.Builder(
                    text = PlainComplicationText.Builder(solarTimes.localFormattedTime).build(),
                    contentDescription = PlainComplicationText.Builder("${airport.name} Time").build()
                )
                    .setTitle(PlainComplicationText.Builder(airport.code).build())
                    .setTapAction(tapIntent)
                    .build()
            }
            ComplicationType.LONG_TEXT -> {
                LongTextComplicationData.Builder(
                    text = PlainComplicationText.Builder("${airport.code} ${airport.city} • ${solarTimes.localFormattedTime}").build(),
                    contentDescription = PlainComplicationText.Builder("${airport.name} Time").build()
                )
                    .setTitle(PlainComplicationText.Builder(airport.name).build())
                    .setTapAction(tapIntent)
                    .build()
            }
            ComplicationType.RANGED_VALUE -> {
                val currentHour = solarTimes.localFormattedTime.substringBefore(":").toFloatOrNull() ?: 12f
                RangedValueComplicationData.Builder(
                    value = currentHour,
                    min = 0f,
                    max = 24f,
                    contentDescription = PlainComplicationText.Builder("${airport.code} ${solarTimes.localFormattedTime}").build()
                )
                    .setText(PlainComplicationText.Builder(solarTimes.localFormattedTime).build())
                    .setTitle(PlainComplicationText.Builder(airport.code).build())
                    .setTapAction(tapIntent)
                    .build()
            }
            else -> null
        }

        listener.onComplicationData(complicationData)
    }
}
