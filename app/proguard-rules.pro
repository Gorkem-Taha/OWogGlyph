# Official Nothing Glyph Matrix SDK (AIDL + binder interfaces)
-keep class com.nothing.ketchum.** { *; }
-keep class com.nothing.thirdparty.** { *; }
-dontwarn com.nothing.ketchum.**
-dontwarn com.nothing.thirdparty.**

# OWogGlyph @Serializable models & JSON codecs (core + store persistence)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.owog.glyph.core.**$$serializer { *; }
-keepclassmembers class dev.owog.glyph.core.** {
    *** Companion;
}
-keepclasseswithmembers class dev.owog.glyph.core.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class dev.owog.glyph.core.** { *; }
-keep class dev.owog.glyph.data.GlyphStoreData** { *; }

# Android services & broadcast receivers
-keep class dev.owog.glyph.service.** { *; }
