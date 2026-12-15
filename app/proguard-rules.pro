# ProGuard / R8 Full-Mode rules for AverageJoeTrading (release bundle)

-keepattributes SourceFile,LineNumberTable,Signature,*Annotation*,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

# Preserve @Keep and Firebase Firestore @IgnoreExtraProperties data models
-keep @androidx.annotation.Keep class * {
    *;
}
-keepclassmembers @androidx.annotation.Keep class * {
    *;
}
-keep @com.google.firebase.firestore.IgnoreExtraProperties class * {
    *;
}
-keepclassmembers @com.google.firebase.firestore.IgnoreExtraProperties class * {
    *;
}
-keepclassmembers class * {
    @com.google.firebase.firestore.PropertyName <fields>;
    @com.google.firebase.firestore.PropertyName <methods>;
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
}

# Preserve enum reflection methods used by Firestore/serialization
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Preserve Firebase App Check providers (Credential Manager & GoogleID include consumer AAR keep rules)
-keep class com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory { *; }
-keep class com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory { *; }

# Silence harmless optional platform warnings from OkHttp / Conscrypt / JSR305
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn okhttp3.internal.platform.**
