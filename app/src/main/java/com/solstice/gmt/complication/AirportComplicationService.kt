package com.solstice.gmt.complication

import android.app.PendingIntent
import android.content.Intent
import android.icu.util.TimeZone
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.data.TimeFormatComplicationText
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceService
import androidx.wear.watchface.complications.datasource.ComplicationRequest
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
                    contentDescription = PlainComplicationText.Builder("Selected Airport Time").build()
                )
                    .setTitle(PlainComplicationText.Builder("DEN").build())
                    .setTapAction(tapIntent)
                    .build()
            }
            ComplicationType.LONG_TEXT -> {
                LongTextComplicationData.Builder(
                    text = PlainComplicationText.Builder("14:32").build(),
                    contentDescription = PlainComplicationText.Builder("Selected Airport Time").build()
                )
                    .setTitle(PlainComplicationText.Builder("DEN · Denver").build())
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
        val liveAirportTime = TimeFormatComplicationText.Builder("HH:mm")
            .setTimeZone(TimeZone.getTimeZone(airport.zoneId))
            .build()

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
                    .setTapAction(tapIntent)
                    .build()
            }
            ComplicationType.LONG_TEXT -> {
                LongTextComplicationData.Builder(
                    text = liveAirportTime,
                    contentDescription = PlainComplicationText.Builder("${airport.name} Time").build()
                )
                    .setTitle(PlainComplicationText.Builder("${airport.code} · ${airport.city}").build())
                    .setTapAction(tapIntent)
                    .build()
            }
            else -> null
        }

        listener.onComplicationData(complicationData)
    }
}
