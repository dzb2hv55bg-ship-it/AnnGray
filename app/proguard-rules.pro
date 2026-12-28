# Room opens generated databases (including WorkManager's) by reflection.
# R8 full mode needs an explicit no-argument constructor keep rule.
-keep class * extends androidx.room.RoomDatabase {
    public <init>();
}
