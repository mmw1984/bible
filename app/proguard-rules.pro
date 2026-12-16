# Tink references Error Prone annotations that are compile-time-only and are not packaged.
-dontwarn com.google.errorprone.annotations.CanIgnoreReturnValue
-dontwarn com.google.errorprone.annotations.CheckReturnValue
-dontwarn com.google.errorprone.annotations.Immutable
-dontwarn com.google.errorprone.annotations.RestrictedApi

# Proto DataStore generated messages are reflectively indexed by protobuf-lite field names.
-keep class com.marcow.bible.core.datastore.proto.** { *; }
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite { <fields>; }
