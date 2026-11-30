# Chanu release rules.

# I do not need to obfuscate or rename the classes since this is an opensource
# code, I want to make reverse engineering from APK to source easier for
# inspection. R8 still shrinks and optimises, it just keeps the original names.
-dontobfuscate

# Keep generic signatures, nested-class links and checked exceptions in the
# dex. Without these attributes a decompiler sees erased types and synthetic
# names, which makes the un-obfuscated build much harder to read. The cost is a
# few kilobytes, not runtime performance.
-keepattributes Signature,InnerClasses,EnclosingMethod,Exceptions

# Keep source file names and line numbers so stack traces and decompiled
# output point back to the original Java file. This is a deliberate
# readability trade-off; remove these two attributes if APK size matters more
# than crash diagnostics.
-keepattributes SourceFile,LineNumberTable

# JNI entry points are bound by class, method and signature name. Keep them
# even though the app currently ships no hand-written native bridge; the
# bundled Cronet library registers a few callbacks through JNI.
-keepclasseswithmembernames class * {
    native <methods>;
}

-keep class com.karako.chanu.data.** { *; }
-keepclassmembers class com.karako.chanu.data.** { *; }

# Jackson uses reflection for model binding.
-keep class com.fasterxml.jackson.** { *; }
-dontwarn com.fasterxml.jackson.**

# Kotlin runtime and coroutines. kotlinx-coroutines ships consumer rules, but
# the rebuild keeps this permissive so reflection-visible debug helpers and
# suspend continuations survive minification.
-keep class kotlin.Metadata { *; }
-keep class kotlinx.coroutines.** { *; }
-dontwarn kotlin.**
-dontwarn kotlinx.coroutines.**

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Cronet
-keep class org.chromium.net.** { *; }
-dontwarn org.chromium.net.**

# Glide
-keep public class * implements com.bumptech.glide.module.GlideModule
-keep class * extends com.bumptech.glide.module.AppGlideModule { <init>(...); }
-keep public enum com.bumptech.glide.load.ImageHeaderParser$** {
    **[] $VALUES;
    public *;
}
-keep class com.bumptech.glide.load.data.ParcelFileDescriptorRewinder$InternalRewinder { *** rewind(); }

# Keep serialized model field names for cached thread/board files.
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    !static !transient <fields>;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}
