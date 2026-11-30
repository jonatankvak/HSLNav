# Project-specific R8/ProGuard rules.
#
# Consumer R8 rules are automatically merged from Hilt, Room, MapLibre Compose /
# MapLibre Native FFI, kotlinx.serialization, OkHttp, and kotlinx.coroutines.
# Apollo Kotlin 5 generates reflection-free Kotlin models and adapters.

# Preserve line number tables so release stack traces can be deobfuscated with mapping.txt,
# while hiding original source file names in the shipped APK.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile