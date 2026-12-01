# Regras R8 / ProGuard do Manga English Assistant (Sprint 06)
# ML Kit, Firebase AI Logic e Room já trazem consumer-proguard-rules embutidas nos AARs.

# Preserva nomes do enum StudyMode persistidos como String no banco Room (HistoryEntity.studyMode)
-keep enum com.mangaenglish.assistant.domain.ai.StudyMode {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Preserva o RoomDatabase e entidades locais
-keep class com.mangaenglish.assistant.data.local.MangaAssistantDatabase { *; }
-keep class com.mangaenglish.assistant.data.local.entity.** { *; }

# Remove logs de debug/verbose no APK de release para reduzir overhead em dispositivos de 2 GB RAM
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
