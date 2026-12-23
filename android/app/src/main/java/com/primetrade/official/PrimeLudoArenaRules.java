package com.primetrade.official;

/** Shared, pure rules for Android's server-hosted Ludo private tables. */
final class PrimeLudoArenaRules {
    private PrimeLudoArenaRules() {}

    static boolean supportsPlayerCount(int players){
        return players>=2&&players<=4;
    }

    static int seatsRemaining(int currentPlayers,int capacity){
        if(!supportsPlayerCount(capacity))return 0;
        return Math.max(0,capacity-Math.max(0,currentPlayers));
    }

    static boolean canHostStart(boolean offlineMatch,boolean waiting,int mySeat,
            int currentPlayers,int capacity){
        return !offlineMatch&&waiting&&mySeat==0&&supportsPlayerCount(capacity)
                &&currentPlayers==capacity;
    }
}
