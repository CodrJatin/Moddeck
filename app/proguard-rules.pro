# Tile services and activities are kept through the manifest; nothing extra needed yet.

# WhatsApp unread reader: LiteRT-LM is called from native code (JNI), which R8 can't see.
-keep class com.google.ai.edge.litertlm.** { *; }
-dontwarn com.google.ai.edge.litertlm.**

# Permission setup (core/adb): libadb looks up Conscrypt by name (OpenSSLProvider, and
# Conscrypt.exportKeyingMaterial for pairing), and Conscrypt and Spake2 are called from
# native code. Keep them whole so R8 doesn't strip or rename what JNI and reflection need.
-keep class org.conscrypt.** { *; }
-dontwarn org.conscrypt.**
-keep class io.github.muntashirakon.crypto.spake2.** { *; }
-keep class io.github.muntashirakon.adb.** { *; }
-dontwarn org.bouncycastle.**
