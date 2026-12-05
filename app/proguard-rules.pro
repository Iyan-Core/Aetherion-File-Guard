# Aetherion FileGuard Pro - ProGuard / R8
-keep class com.aetherion.fileguard.data.** { *; }
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-dontwarn kotlinx.coroutines.**
-dontwarn androidx.room.paging.**
