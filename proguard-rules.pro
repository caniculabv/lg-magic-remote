-keep public class dev.neon.lgremote.MainActivity {
    public <init>();
}
-keep public class dev.neon.lgremote.TvKeepAliveService {
    *;
}
-keepclassmembers class dev.neon.lgremote.MainActivity {
    public void on*(...);
}
-dontwarn android.**
-dontobfuscate
