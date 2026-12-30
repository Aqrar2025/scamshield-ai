# libphonenumber loads its metadata by resource name
-keep class com.google.i18n.phonenumbers.** { *; }
-keepattributes *Annotation*, InnerClasses, Signature
-dontwarn org.slf4j.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
# Android finds Google's account picker by name
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
# The native part of ONNX Runtime finds its Java classes by name
-keep class ai.onnxruntime.** { *; }
