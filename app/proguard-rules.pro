# Keep line numbers and source file names so crash reports stay readable after R8.
-keepattributes LineNumberTable,SourceFile

# Preserve class names of the app and core engine (crash traces and error messages
# reference them); R8 can still shrink/obfuscate everything else.
-keepnames class dev.hlmv.app.** { *; }
-keepnames class dev.hlmv.core.** { *; }

# kotlinx.coroutines may reflect on Continuation/linked classes in stack traces.
-dontwarn kotlinx.coroutines.**
