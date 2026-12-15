# Reached by reflection, so the names have to survive R8.

# The JavaScript bridge: every method the web UI calls by name.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.hellbuilder.app.MainActivity$Bridge { *; }

# A module's own bot-command handler is loaded by name from bot.json.
-keep class com.hellbuilder.app.modules.**.CommandEntry { *; }

# Anything the manifest names is kept by the Android Gradle plugin already; these are
# the pieces that are looked up by string instead.
-keep class com.hellbuilder.app.BotCommands { *; }
-keep class com.hellbuilder.app.ModuleCommands { *; }
-keepclassmembers class * extends android.content.BroadcastReceiver {
    public void onReceive(android.content.Context, android.content.Intent);
}

# Keep the line numbers so a crash still points at the right place in the log.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
