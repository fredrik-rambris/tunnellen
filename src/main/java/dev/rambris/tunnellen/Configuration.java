package dev.rambris.tunnellen;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

/**
 * @param socksPodSuffix   Optional override identifying this developer for cluster
 *                         SOCKS pod names ({@code tunnellen-socks-<suffix>}), so
 *                         multiple developers sharing a cluster don't collide on
 *                         the same pod name. Falls back to the {@code user.name}
 *                         system property when absent -- see
 *                         {@link Main#resolveSocksPodSuffix(Configuration)}.
 * @param socksKeepAlive   How long a cluster SOCKS pod may go without a heartbeat
 *                         from tunnellen before it shuts itself down (e.g. when the
 *                         laptop running tunnellen sleeps or loses its network).
 *                         Absent means no watchdog: the pod runs until tunnellen
 *                         deletes it.
 * @param socksIdleTimeout How long a cluster SOCKS tunnel may go without relaying
 *                         any connection before tunnellen shuts it down. It is
 *                         started again on demand by the next connection. Absent
 *                         means cluster tunnels are never shut down for idleness.
 */
public record Configuration(List<String> groups, List<Tunnel> portForwards, Duration keepAliveInterval, Duration refreshInterval, int port, boolean killProc, Optional<String> socksPodSuffix,
                            Optional<Duration> socksKeepAlive, Optional<Duration> socksIdleTimeout) {

    public Configuration(List<String> groups, List<Tunnel> portForwards, Duration keepAliveInterval, Duration refreshInterval, int port, boolean killProc, Optional<String> socksPodSuffix) {
        this(groups, portForwards, keepAliveInterval, refreshInterval, port, killProc, socksPodSuffix, Optional.empty(), Optional.empty());
    }

    public Configuration withKeepAliveInterval(Duration keepAliveInterval) {
        return new Configuration(groups, portForwards, keepAliveInterval, refreshInterval, port, killProc, socksPodSuffix, socksKeepAlive, socksIdleTimeout);
    }

    public Configuration withRefreshInterval(Duration refreshInterval) {
        return new Configuration(groups, portForwards, keepAliveInterval, refreshInterval, port, killProc, socksPodSuffix, socksKeepAlive, socksIdleTimeout);
    }

    public Configuration withPort(int port) {
        return new Configuration(groups, portForwards, keepAliveInterval, refreshInterval, port, killProc, socksPodSuffix, socksKeepAlive, socksIdleTimeout);
    }

    public Configuration withGroups(List<String> groups) {
        return new Configuration(groups, portForwards, keepAliveInterval, refreshInterval, port, killProc, socksPodSuffix, socksKeepAlive, socksIdleTimeout);
    }

    public Configuration withSocksKeepAlive(Optional<Duration> socksKeepAlive) {
        return new Configuration(groups, portForwards, keepAliveInterval, refreshInterval, port, killProc, socksPodSuffix, socksKeepAlive, socksIdleTimeout);
    }

    public Configuration withSocksIdleTimeout(Optional<Duration> socksIdleTimeout) {
        return new Configuration(groups, portForwards, keepAliveInterval, refreshInterval, port, killProc, socksPodSuffix, socksKeepAlive, socksIdleTimeout);
    }
}
