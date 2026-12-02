# Custom ProGuard rules for the app
# kotlinx.serialization, Room, and WorkManager ship their own consumer rules — no app-level rules needed.

# Keep source file and line number info for readable crash traces
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
