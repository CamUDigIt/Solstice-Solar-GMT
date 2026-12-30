# Solstice Solar GMT ProGuard / R8 rules
# Keep manifest-declared Wear OS entry points (Activity, TileService, ComplicationDataSourceService)
-keep class com.solstice.gmt.ui.AirportPickerActivity { *; }
-keep class com.solstice.gmt.tile.AirportTileService { *; }
-keep class com.solstice.gmt.complication.AirportComplicationService { *; }
