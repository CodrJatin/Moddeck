# Tile services and activities are kept through the manifest; nothing extra needed yet.

# WhatsApp unread reader: LiteRT-LM is called from native code (JNI), which R8 can't see.
-keep class com.google.ai.edge.litertlm.** { *; }
-dontwarn com.google.ai.edge.litertlm.**
