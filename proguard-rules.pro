-keep public class dev.neon.lgremote.MainActivity {
    public <init>();
}
-keepclassmembers class dev.neon.lgremote.MainActivity {
    public void on*(...);
}
-dontwarn android.**
-dontobfuscate
