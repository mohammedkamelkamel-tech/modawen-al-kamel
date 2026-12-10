# ==============================================================================
# Modawen Al-Kamel (مدونة الكامل) — Unified R8 / ProGuard Keep Rules
# Ensures 100% runtime stability with isMinifyEnabled = true & isShrinkResources = true
# ==============================================================================

# Preserve annotations, generics, inner classes, and readable stack traces
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable

# --- Kotlin & Coroutines ---
-keep class kotlin.Metadata { *; }
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# --- Jetpack Compose & SavedState / Lifecycle / ViewModel ---
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keep class * implements androidx.lifecycle.ViewModelProvider$Factory {
    <init>(...);
    public androidx.lifecycle.ViewModel create(...);
}
-keep class com.example.viewmodel.** { *; }
-keepclassmembers enum com.example.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# --- Room Database, Entities, DAOs, Converters & Query Models ---
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class com.example.model.** { *; }
-keep class com.example.data.ModawenDatabase { *; }
-keep class com.example.data.ModawenDatabase_Impl { *; }
-keep class com.example.data.Converters { *; }
-keep class com.example.data.dao.** { *; }
-keep class com.example.data.repository.** { *; }

# --- WorkManager & BroadcastReceivers (Daily/Hourly Drive & SAF Backup) ---
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends android.content.BroadcastReceiver {
    public <init>();
}
-keep class com.example.data.DailyDriveBackupWorker { *; }
-keep class com.example.data.HourlyDriveSyncWorker { *; }
-keep class com.example.data.AutoBackupReceiver { *; }
-keep class com.example.data.BootBackupReceiver { *; }
-keep class com.example.data.AutoBackupScheduler { *; }
-keep class com.example.data.AutoBackupPreferences { *; }
-keep class com.example.data.BackupExecutionCoordinator { *; }
-keep class com.example.data.DatabaseBackupManager { *; }
-keep class com.example.data.DriveAuthTokenManager { *; }
-keep class com.example.data.GoogleDriveRestClient { *; }

# --- PDF Smart Import (PDFBox-Android), Report Export, Profile Branding & Messaging ---
-keep class com.example.data.SmartPdfReportParser { *; }
-keep class com.example.data.ParsedPdfReport { *; }
-keep class com.example.data.ParsedPdfEntry { *; }
-keep class com.example.data.PdfReportSection { *; }
-keep class com.example.data.ReportExporter { *; }
-keep class com.example.data.ReportRequest { *; }
-keep class com.example.data.ReportType { *; }
-keep class com.example.data.ReportExportFormat { *; }
-keep class com.example.data.ProfileBrandingStore { *; }
-keep class com.example.data.MessageDispatcher { *; }
-keep class com.example.data.AppSecurityManager { *; }
-keep class com.example.data.ContactPickerHelper { *; }
-keep class com.example.data.ArabicNumberToWords { *; }
-keep class com.example.PendingDriveDeepLink { *; }

# --- Offline Ed25519 Licensing & BouncyCastle RFC 8032 ---
-keep class com.example.data.license.** { *; }
-keep class org.bouncycastle.crypto.signers.Ed25519Signer { *; }
-keep class org.bouncycastle.crypto.params.Ed25519PublicKeyParameters { *; }
-keep class org.bouncycastle.math.ec.rfc8032.Ed25519 { *; }
-keep class org.bouncycastle.math.ec.rfc8032.Ed25519$** { *; }
-keep class org.bouncycastle.math.ec.rfc7748.** { *; }
-keep class org.bouncycastle.crypto.digests.SHA512Digest { *; }
-keep class org.bouncycastle.crypto.digests.LongDigest { *; }

# PDFBox-Android reflection / operator / encoding / font loading entry points
-keep class com.tom_roush.pdfbox.android.PDFBoxResourceLoader { *; }
-keep class * extends com.tom_roush.pdfbox.contentstream.operator.OperatorProcessor { *; }
-keep class * extends com.tom_roush.pdfbox.pdmodel.encryption.SecurityHandler { *; }
-keep class * extends com.tom_roush.pdfbox.pdmodel.font.encoding.Encoding { *; }
-keep class com.tom_roush.pdfbox.pdmodel.font.FontMapperImpl { *; }
-keep class com.tom_roush.fontbox.cmap.** { *; }

# --- Google Play Services Auth & OkHttp ---
-keep class com.google.android.gms.auth.** { *; }
-keep class com.google.android.gms.common.api.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**

# Optional PDFBox JPEG2000 decoder is not bundled; JPX images remain unsupported as before.
-dontwarn com.gemalto.jp2.**

# Optional TLS & unused BouncyCastle post-quantum providers; Android uses its platform TLS provider.
-dontwarn org.bouncycastle.jsse.**
-dontwarn org.bouncycastle.pqc.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
