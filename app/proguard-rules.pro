# Retrofit
-keepattributes Signature
-keepattributes *Annotation*
-keep class retrofit2.** { *; }
-keepclasseswithmembers class * {
    @retrofit2.http.* <methods>;
}

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.glyph.launcher.**$$serializer { *; }
-keepclassmembers class com.glyph.launcher.** {
    *** Companion;
}
-keepclasseswithmembers class com.glyph.launcher.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Data Models (Critical for JSON Parsing & Room)
-keep class com.glyph.launcher.data.remote.dto.** { *; }
-keep class com.glyph.launcher.domain.model.** { *; }
-keep class com.glyph.launcher.data.local.entity.** { *; }

# Room
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Compose 1.6 + Lifecycle 2.8: Lifecycle looks up Compose's LocalLifecycleOwner by name at
# run time. Without this rule R8 renames it and every screen fails at start with
# "CompositionLocal LocalLifecycleOwner not present". Can go once Compose is 1.7 or newer.
-if public class androidx.compose.ui.platform.AndroidCompositionLocals_androidKt {
    public static *** getLocalLifecycleOwner();
}
-keep public class androidx.compose.ui.platform.AndroidCompositionLocals_androidKt {
    public static *** getLocalLifecycleOwner();
}
