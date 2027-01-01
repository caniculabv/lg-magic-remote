-keep public class dev.neon.lgremote.MainActivity {
    public <init>();
}
-keep public class dev.neon.lgremote.TvKeepAliveService {
    *;
}
-keep public class dev.neon.lgremote.EpgScheduleService {
    *;
}
-keep public class dev.neon.lgremote.EpgWakeReceiver {
    *;
}
-keep public class dev.neon.lgremote.EpgWakeReceiver$BootReceiver {
    *;
}
-keepclassmembers class dev.neon.lgremote.MainActivity {
    public void on*(...);
}
-dontwarn android.**
-dontobfuscate
