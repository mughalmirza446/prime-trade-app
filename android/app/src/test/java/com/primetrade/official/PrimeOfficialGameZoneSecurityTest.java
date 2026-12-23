package com.primetrade.official;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class PrimeOfficialGameZoneSecurityTest {
    @Test public void officialHttpsOriginIsAllowed() {
        assertTrue(PrimeOfficialGameZoneActivity.isTrustedGameZoneUrl(
                "https://prime-trade-v14.hatchable.site/games.html"));
        assertTrue(PrimeOfficialGameZoneActivity.isTrustedGameZoneUrl(
                "https://PRIME-TRADE-V14.HATCHABLE.SITE:443/api/game-zone-hub"));
    }

    @Test public void plainHttpIsRejected() {
        assertFalse(PrimeOfficialGameZoneActivity.isTrustedGameZoneUrl(
                "http://prime-trade-v14.hatchable.site/games.html"));
    }

    @Test public void lookalikeAndExternalHostsAreRejected() {
        assertFalse(PrimeOfficialGameZoneActivity.isTrustedGameZoneUrl(
                "https://prime-trade-v14.hatchable.site.attacker.example/games.html"));
        assertFalse(PrimeOfficialGameZoneActivity.isTrustedGameZoneUrl(
                "https://attacker.example/games.html"));
    }

    @Test public void nonstandardPortsAndUserInfoAreRejected() {
        assertFalse(PrimeOfficialGameZoneActivity.isTrustedGameZoneUrl(
                "https://prime-trade-v14.hatchable.site:8443/games.html"));
        assertFalse(PrimeOfficialGameZoneActivity.isTrustedGameZoneUrl(
                "https://attacker.example@prime-trade-v14.hatchable.site/games.html"));
    }

    @Test public void malformedAndJavascriptUrlsAreRejected() {
        assertFalse(PrimeOfficialGameZoneActivity.isTrustedGameZoneUrl("javascript:alert(1)"));
        assertFalse(PrimeOfficialGameZoneActivity.isTrustedGameZoneUrl("not a url"));
        assertFalse(PrimeOfficialGameZoneActivity.isTrustedGameZoneUrl(null));
    }
}
