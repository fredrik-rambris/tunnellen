package dev.rambris.tunnellen;

import org.junit.jupiter.api.Test;
import org.snakeyaml.engine.v2.api.Load;
import org.snakeyaml.engine.v2.api.LoadSettings;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClusterSocksTunnelTest {

    @Test
    void slugifyUsernameLowercasesAndKeepsSimpleNames() {
        assertEquals("fredrik", ClusterSocksTunnel.slugifyUsername("fredrik"));
        assertEquals("fredrik", ClusterSocksTunnel.slugifyUsername("Fredrik"));
    }

    @Test
    void slugifyUsernameCollapsesInvalidCharsToSingleDash() {
        assertEquals("john-doe", ClusterSocksTunnel.slugifyUsername("john.doe"));
        assertEquals("a-b-c", ClusterSocksTunnel.slugifyUsername("a_b/c"));
        assertEquals("f-o-o", ClusterSocksTunnel.slugifyUsername("f!!o??o"));
    }

    @Test
    void slugifyUsernameTrimsLeadingAndTrailingDashes() {
        assertEquals("foo", ClusterSocksTunnel.slugifyUsername(".foo."));
        assertEquals("foo", ClusterSocksTunnel.slugifyUsername("---foo---"));
    }

    @Test
    void slugifyUsernameFallsBackWhenNothingUsableRemains() {
        assertEquals("user", ClusterSocksTunnel.slugifyUsername("???"));
        assertEquals("user", ClusterSocksTunnel.slugifyUsername(""));
    }

    @Test
    void differentUsernamesProduceDifferentSlugs() {
        // Regression test for the multi-developer collision: the pod name
        // (tunnellen-socks-<slug>) is derived from this slug, so two
        // developers on the same context must not collide here.
        assertEquals("fredrik", ClusterSocksTunnel.slugifyUsername("fredrik"));
        assertEquals("jane", ClusterSocksTunnel.slugifyUsername("jane"));
    }

    private static ClusterSocksTunnel tunnel() {
        return new ClusterSocksTunnel("bhg-dev", 9990, "user1", "pass1", "fredrik");
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> parse(String yaml) {
        return (Map<String, Object>) new Load(LoadSettings.builder().build()).loadFromString(yaml);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> containers(Map<String, Object> pod) {
        return (List<Map<String, Object>>) ((Map<String, Object>) pod.get("spec")).get("containers");
    }

    @SuppressWarnings("unchecked")
    private static String env(Map<String, Object> container, String name) {
        return ((List<Map<String, Object>>) container.get("env")).stream()
                .filter(e -> name.equals(e.get("name")))
                .map(e -> (String) e.get("value"))
                .findFirst().orElse(null);
    }

    @Test
    void manifestProxyListensOnlyOnIpv4Loopback() {
        var pod = parse(tunnel().manifestYaml());
        var proxies = containers(pod);

        // Only one proxy: GKE pods have no IPv6 loopback, so a [::1] listener
        // fails to bind and keeps the pod from ever becoming Ready.
        assertEquals(List.of("socks"), proxies.stream().map(c -> c.get("name")).toList());
        assertEquals("127.0.0.1", env(proxies.getFirst(), "PROXY_LISTEN_IP"));
        assertEquals("user1", env(proxies.getFirst(), "PROXY_USER"));
        assertEquals("pass1", env(proxies.getFirst(), "PROXY_PASSWORD"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void manifestHasNoWatchdogWithoutKeepAlive() {
        var pod = parse(tunnel().manifestYaml());

        assertEquals("tunnellen-socks-fredrik", ((Map<String, Object>) pod.get("metadata")).get("name"));
        assertNull(((Map<String, Object>) pod.get("spec")).get("shareProcessNamespace"));
        assertFalse(containers(pod).stream().anyMatch(c -> "watchdog".equals(c.get("name"))));
    }

    @Test
    @SuppressWarnings("unchecked")
    void manifestAddsWatchdogWithKeepAlive() {
        var t = tunnel();
        t.setPodKeepAlive(Optional.of(Duration.ofMinutes(5)));
        var pod = parse(t.manifestYaml());
        var spec = (Map<String, Object>) pod.get("spec");

        assertEquals(true, spec.get("shareProcessNamespace"));
        assertEquals("Never", spec.get("restartPolicy"));
        var watchdog = containers(pod).stream().filter(c -> "watchdog".equals(c.get("name"))).findFirst().orElseThrow();
        assertEquals("300", env(watchdog, "KEEPALIVE_SECONDS"));
        assertEquals(List.of("sh", "-c"), watchdog.get("command"));
        var script = (String) ((List<Object>) watchdog.get("args")).getFirst();
        assertTrue(script.contains("nc -l -s 127.0.0.1 -p " + ClusterSocksTunnel.HEARTBEAT_PORT), script);
        assertTrue(script.contains("kill -TERM -1"), script);
        assertTrue(script.contains("date +%s"), script);
    }

    @Test
    void keepAliveIsRoundedUpToWholeSeconds() {
        var t = tunnel();
        t.setPodKeepAlive(Optional.of(Duration.ofMillis(1500)));
        var watchdog = containers(parse(t.manifestYaml())).stream()
                .filter(c -> "watchdog".equals(c.get("name"))).findFirst().orElseThrow();
        assertEquals("2", env(watchdog, "KEEPALIVE_SECONDS"));
    }

    @Test
    void isIdleOnlyAfterTimeoutWithNoOpenConnections() {
        var t = tunnel();
        var timeout = Duration.ofMinutes(5);
        var now = Instant.now();

        assertFalse(t.isIdle(timeout, now));
        assertTrue(t.isIdle(timeout, now.plus(timeout).plusSeconds(1)));

        t.connectionOpened();
        assertFalse(t.isIdle(timeout, now.plus(Duration.ofHours(2))), "an open connection keeps the tunnel in use");

        t.connectionClosed();
        var closedAt = Instant.now();
        assertFalse(t.isIdle(timeout, closedAt.plusSeconds(60)));
        assertTrue(t.isIdle(timeout, closedAt.plus(timeout).plusSeconds(1)));
    }

    @Test
    void ensureStartedIsANoOpWhenNotSuspended() {
        var t = tunnel();
        assertFalse(t.isSuspended());
        assertTrue(t.ensureStarted());
        assertFalse(t.isBusy());
    }
}
