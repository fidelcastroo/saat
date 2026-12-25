# Saat v1.2 R8 / ProGuard kuralları (gerçek kaynak paketi: com.example)
# Not: applicationId = "com.aistudio.saat.qvkxmp" (değiştirilmez),
# kaynak kodu ve manifest sınıfları com.example.* paketindedir.

# Stack trace ve R8 satır bilgisi koruması
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# Manifest bileşenleri (Direct Boot, Alarm, WakeLock, ForegroundService, CallScreeningService)
-keep class com.example.MainActivity { *; }
-keep class com.example.FullScreenAlarmActivity { *; }
-keep class com.example.service.AlarmForegroundService { *; }
-keep class com.example.service.SaatCallScreeningService { *; }
-keep class com.example.receiver.AlarmReceiver { *; }
-keep class com.example.receiver.BootReceiver { *; }
-keep class com.example.system.AlarmScheduler { *; }
-keep class com.example.system.FocusGuard { *; }

# Veri modelleri ve enum adları (DataStore JSON geriye dönük uyumluluk)
-keep class com.example.data.** { *; }
-keepclassmembers enum com.example.data.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    **[] $VALUES;
}

# org.json ve DataStore güvenli tutma
-keep class org.json.** { *; }
-keep class androidx.datastore.** { *; }

# Kotlin coroutines ve AndroidX Lifecycle güvenli kurallar
-dontwarn kotlinx.coroutines.**
-dontwarn org.jetbrains.annotations.**
