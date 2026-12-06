package com.primetrade.official;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.net.HttpURLConnection;

import org.junit.Test;

/** JVM tests for the native app's strict HTTPS/API-origin boundary. */
public final class OfficialHttpTest {

    @Test
    public void acceptsOnlyOfficialHttpsApiAndBlocksRedirects() throws Exception {
        HttpURLConnection connection = OfficialHttp.open(
                "https://prime-trade-v14.hatchable.site/api/data?type=customers");
        try {
            assertEquals("prime-trade-v14.hatchable.site", connection.getURL().getHost());
            assertEquals("https", connection.getURL().getProtocol());
            assertEquals("application/json", connection.getRequestProperty("Accept"));
            assertFalse("Session-bearing API requests must not follow redirects",
                    connection.getInstanceFollowRedirects());
        } finally {
            connection.disconnect();
        }
    }

    @Test
    public void rejectsPlainHttp() {
        assertThrows(SecurityException.class, () ->
                OfficialHttp.open("http://prime-trade-v14.hatchable.site/api/data"));
    }

    @Test
    public void rejectsForeignHttpsHosts() {
        assertThrows(SecurityException.class, () ->
                OfficialHttp.open("https://example.com/api/data"));
    }

    @Test
    public void rejectsUnexpectedPorts() {
        assertThrows(SecurityException.class, () ->
                OfficialHttp.open("https://prime-trade-v14.hatchable.site:8443/api/data"));
    }

    @Test
    public void rejectsNonApiPaths() {
        assertThrows(SecurityException.class, () ->
                OfficialHttp.open("https://prime-trade-v14.hatchable.site/login"));
    }

    @Test
    public void rejectsEmbeddedCredentialsAndFragments() {
        assertThrows(SecurityException.class, () ->
                OfficialHttp.open("https://user:password@prime-trade-v14.hatchable.site/api/data"));
        assertThrows(SecurityException.class, () ->
                OfficialHttp.open("https://prime-trade-v14.hatchable.site/api/data#fragment"));
    }
}
