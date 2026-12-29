# Enterweb Slinger Production ProGuard / R8 Hardening Rules

# ------------------------------------------------------------------------------
# Suppress Warnings for Optional JVM References Unused on Android
# ------------------------------------------------------------------------------
-dontwarn javax.el.**
-dontwarn sun.security.**
-dontwarn net.engio.mbassy.**
-dontwarn net.i2p.crypto.eddsa.**

# ------------------------------------------------------------------------------
# Kotlin & Kotlinx Serialization Keep Rules
# ------------------------------------------------------------------------------
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
# Kotlinx Serialization runtime/reflection keep rules are bundled by
# org.jetbrains.kotlinx:kotlinx-serialization-core-jvm:1.8.0; retain explicit
# @Serializable and app $$serializer guards below as a minimal safety net.
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}
-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1>$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class in.enterweb.slinger.**$$serializer { *; }


# ------------------------------------------------------------------------------
# Hilt & Dagger Dependency Injection
# ------------------------------------------------------------------------------
-keep class * extends dagger.hilt.internal.UnstableApi

-dontwarn dagger.hilt.**

# ------------------------------------------------------------------------------
# Room Database, Entities, DAOs & Glance Widgets
# ------------------------------------------------------------------------------
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
# RoomDatabase subclass retention is bundled by androidx.room:room-runtime-android:2.8.5
-dontwarn androidx.room.**
-keep class androidx.glance.** { *; }

# ------------------------------------------------------------------------------
# Navigation Compose & Slinger Navigation Models
# ------------------------------------------------------------------------------
-keep class in.enterweb.slinger.core.sessions.navigation.SlingerDestination** { *; }

# ------------------------------------------------------------------------------
# Security, Cryptography & BouncyCastle Argon2
# ------------------------------------------------------------------------------
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**
-keep class in.enterweb.slinger.core.security.** { *; }

# ------------------------------------------------------------------------------
# Network Protocols, SIEM, VPN & Enterprise SDKs
# ------------------------------------------------------------------------------
# WireGuard JNI / Tunnel
-keep class com.wireguard.** { *; }
-dontwarn com.wireguard.**

# SNMP4J
-keep class org.snmp4j.** { *; }
-dontwarn org.snmp4j.**

# UnboundID LDAP SDK
-keep class com.unboundid.** { *; }
-dontwarn com.unboundid.**

# SSHJ, SMBJ, JGit, Paho MQTT, AppAuth, JSON
-keep class com.hierynomus.** { *; }
-keep class net.schmizz.sshj.** { *; }
-keep class org.eclipse.jgit.** { *; }
-keep class org.eclipse.paho.** { *; }
-keep class net.openid.appauth.** { *; }
-keep class org.json.** { *; }
-dontwarn com.hierynomus.**
-dontwarn net.schmizz.sshj.**
-dontwarn org.eclipse.jgit.**
-dontwarn org.eclipse.paho.**
-dontwarn net.openid.appauth.**

# gRPC & Protobuf
-keep class io.grpc.** { *; }
-keep class com.google.protobuf.** { *; }
-dontwarn io.grpc.**
-dontwarn com.google.protobuf.**

# USB Serial Drivers
-keep class com.hoho.android.usbserial.** { *; }

# OkHttp & Ktor
-keep class okhttp3.** { *; }
-dontwarn okhttp3.**
-keep class io.ktor.** { *; }
-dontwarn io.ktor.**

# ML Kit & CameraX
-keep class com.google.mlkit.** { *; }
-keep class androidx.camera.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn androidx.camera.**

# ------------------------------------------------------------------------------
# Enterweb Slinger AIOps & Companion Agent Models
# ------------------------------------------------------------------------------
-keep class in.enterweb.slinger.core.network.CompanionTask** { *; }
-keep class in.enterweb.slinger.core.network.CompanionTaskOutput** { *; }
-keep class in.enterweb.slinger.core.network.firewall.model.** { *; }
-keep class in.enterweb.slinger.feature.aiops.engine.** { *; }
-keep class in.enterweb.slinger.feature.aiops.data.** { *; }

# WorkManager & HiltWorker
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep @androidx.hilt.work.HiltWorker class * extends androidx.work.ListenableWorker {
    public <init>(...);
}
-keep class androidx.hilt.work.HiltWorkerFactory { *; }
-keep class * implements androidx.hilt.work.WorkerAssistedFactory { *; }
-keep class * extends androidx.work.ListenableWorker {
    @dagger.assisted.AssistedInject <init>(...);
}
-keep class in.enterweb.slinger.feature.pulse.worker.LanIntrusionWorker { *; }
-keep class in.enterweb.slinger.feature.pulse.worker.LanIntrusionWorker_Factory { *; }
