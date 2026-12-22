package com.primetrade.official;

import android.app.ActivityManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Debug;

/**
 * PRIME CORE Runtime Unit.
 * Collects a small, local-only device resource snapshot for adaptive UI guidance.
 * It never changes Android CPU settings, allocates extra heap, or reads business data.
 */
public final class PrimeCoreRuntimeUnit {
    private static final String PREFS = "pt_prime_core_memory_v1";
    private static final int SCHEMA_VERSION = 1;

    private PrimeCoreRuntimeUnit() {}

    public static final class Snapshot {
        public final int cpuCores;
        public final long totalRamMb;
        public final long availableRamMb;
        public final int appPssMb;
        public final boolean lowMemory;
        public final String recommendedTier;
        public final long scanCount;
        public final long lastScanAt;

        Snapshot(int cpuCores,long totalRamMb,long availableRamMb,int appPssMb,
                 boolean lowMemory,String recommendedTier,long scanCount,long lastScanAt) {
            this.cpuCores=cpuCores;
            this.totalRamMb=totalRamMb;
            this.availableRamMb=availableRamMb;
            this.appPssMb=appPssMb;
            this.lowMemory=lowMemory;
            this.recommendedTier=recommendedTier;
            this.scanCount=scanCount;
            this.lastScanAt=lastScanAt;
        }
    }

    /** Pure tier selection function, covered by JVM unit tests. */
    public static String recommendedTier(int cpuCores,long totalRamMb,long availableRamMb) {
        if(cpuCores<=2 || totalRamMb<3072L || availableRamMb<384L) return "LOW";
        if(cpuCores>=8 && totalRamMb>=8192L && availableRamMb>=2048L) return "ULTRA";
        if(cpuCores>=6 && totalRamMb>=6144L && availableRamMb>=1024L) return "HIGH";
        return "BALANCED";
    }

    public static Snapshot inspect(Context context) {
        Context app=context.getApplicationContext();
        ActivityManager manager=(ActivityManager)app.getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo memory=new ActivityManager.MemoryInfo();
        if(manager!=null) manager.getMemoryInfo(memory);

        int cores=Math.max(1,Runtime.getRuntime().availableProcessors());
        long totalMb=Math.max(0L,memory.totalMem/(1024L*1024L));
        long availableMb=Math.max(0L,memory.availMem/(1024L*1024L));
        Debug.MemoryInfo processMemory=new Debug.MemoryInfo();
        Debug.getMemoryInfo(processMemory);
        int appPssMb=Math.max(0,processMemory.getTotalPss()/1024);
        String tier=recommendedTier(cores,totalMb,availableMb);

        SharedPreferences prefs=app.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        long count=prefs.getLong("scan_count",0L)+1L;
        long now=System.currentTimeMillis();
        prefs.edit()
                .putInt("schema_version",SCHEMA_VERSION)
                .putLong("scan_count",count)
                .putLong("last_scan_at",now)
                .putInt("cpu_cores",cores)
                .putLong("total_ram_mb",totalMb)
                .putLong("available_ram_mb",availableMb)
                .putInt("app_pss_mb",appPssMb)
                .putString("recommended_tier",tier)
                .apply();

        return new Snapshot(cores,totalMb,availableMb,appPssMb,memory.lowMemory,tier,count,now);
    }
}
