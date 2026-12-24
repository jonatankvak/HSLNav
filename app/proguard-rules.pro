# Project-specific R8/ProGuard rules.
#
# Consumer R8 rules are automatically merged from Hilt, Room, MapLibre Compose /
# MapLibre Native FFI, kotlinx.serialization, OkHttp, and kotlinx.coroutines.
# Apollo Kotlin 5 generates reflection-free Kotlin models and adapters.

# The Paho MQTT client creates these two classes by name.
-keep class org.eclipse.paho.client.mqttv3.logging.JSR47Logger { <init>(); }
-keep class org.eclipse.paho.client.mqttv3.internal.ResourceBundleCatalog { <init>(); }

# Preserve line number tables so release stack traces can be deobfuscated with mapping.txt,
# while hiding original source file names in the shipped APK.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile