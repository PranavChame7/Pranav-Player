# Preserve Rust JNI bindings & native models
-keep class com.pranavplayer.core.nativebridge.RustVideoCore {
    native <methods>;
}
-keep class com.pranavplayer.core.nativebridge.** { *; }

# Preserve NextLib JNI callbacks, FFmpeg decoders, dav1d, libass & MediaInfo classes
-keep class io.github.anilbeesetti.nextlib.** { *; }
-keepclassmembers class io.github.anilbeesetti.nextlib.** { *; }
-dontwarn io.github.anilbeesetti.nextlib.**

# Preserve Media3 ExoPlayer, Session, Effect, Transformer & RenderersFactory hooks
-keep class androidx.media3.effect.** { *; }
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.session.** { *; }
-keep class androidx.media3.transformer.** { *; }
-dontwarn androidx.media3.**

# Preserve Glance AppWidgets, Quick Settings Tile, Backup models & Services
-keep class com.pranavplayer.app.feature.widget.** { *; }
-keep class com.pranavplayer.app.core.backup.** { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidget
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver
-keep class * extends android.service.quicksettings.TileService
-keep class * extends android.app.Service
-keep class * extends androidx.media3.session.MediaSessionService
-keep class com.pranavplayer.app.core.database.** { *; }
-dontwarn androidx.glance.**

# Preserve Kotlinx Serialization serializers
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class com.pranavplayer.** { *; }

# Preserve Room generated databases, no-arg constructors & WorkManager WorkDatabase
-keep class * extends androidx.room.RoomDatabase {
    void <init>();
}
-keep @androidx.room.Entity class com.pranavplayer.** { *; }
-keep class androidx.work.impl.WorkDatabase { *; }
-keep class androidx.work.impl.WorkDatabase_Impl { *; }
-keep class androidx.work.impl.model.** { *; }
-keep class androidx.work.WorkManagerInitializer { *; }
-keep class androidx.startup.** { *; }
-dontwarn androidx.room.paging.**
-dontwarn androidx.work.**

# Preserve native C++ LibVLC 3.7.6 JNI bindings, video layouts & callbacks
-keep class org.videolan.libvlc.** { *; }
-keepclassmembers class org.videolan.libvlc.** { *; }
-dontwarn org.videolan.libvlc.**
