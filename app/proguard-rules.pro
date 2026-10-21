# Keep Room-generated code and Compose runtime intact (minify is disabled by default in this project).
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.**
