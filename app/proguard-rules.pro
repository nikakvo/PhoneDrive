# libsu uses reflection-free APIs; keep its public classes to be safe.
-keep class com.topjohnwu.superuser.** { *; }
-dontwarn com.topjohnwu.superuser.**

# zstd-jni: native methods and the classes its JNI code looks up by name.
-keep class com.github.luben.zstd.** { *; }
-dontwarn com.github.luben.zstd.**
# commons-compress: optional parts PhoneDrive does not use (brotli, asm, OSGi, Pack200...).
-dontwarn org.brotli.**
-dontwarn org.objectweb.asm.**
-dontwarn org.osgi.**
-dontwarn org.apache.commons.compress.**
-dontwarn org.tukaani.xz.**
