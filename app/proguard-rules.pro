# sshj / BouncyCastle rely on reflection and service loading.
-dontwarn org.bouncycastle.**
-dontwarn net.i2p.crypto.eddsa.**
-keep class net.schmizz.** { *; }
-keep class com.hierynomus.** { *; }
-keep class org.bouncycastle.** { *; }
-keep class net.i2p.crypto.** { *; }

# Keep resource-based service providers (BouncyCastle security provider).
-keep class * extends java.security.Provider { *; }

# Keep Kotlin metadata for reflection used by Compose/runtime.
-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,Signature,InnerClasses,EnclosingMethod

# Keep JSONObject calls (org.json is platform; no rules needed but avoid stripping our models).
-keepclassmembers class org.json.** { *; }

# Optional GSSAPI / Kerberos paths in sshj that the JVM does not bundle on Android.
-dontwarn javax.security.auth.login.LoginContext
-dontwarn org.ietf.jgss.**
