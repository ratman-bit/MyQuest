-keepattributes RuntimeVisibleAnnotations,AnnotationDefault

-keep class com.myquest.data.db.** { *; }
-keep class io.github.muntashirakon.crypto.spake2.** { *; }

-dontwarn com.android.org.conscrypt.SSLParametersImpl
-dontwarn org.apache.harmony.xnet.provider.jsse.SSLParametersImpl
