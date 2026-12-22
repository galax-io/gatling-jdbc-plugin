package org.galaxio.gatling.javaapi.protocol;

import com.zaxxer.hikari.HikariConfig;

import javax.annotation.Nonnull;

/**
 * @deprecated the {@code org.galaxio.gatling.javaapi} facade will be replaced by
 *             {@code org.galaxio.gatling.jdbc.javaapi} in gatling-jdbc-plugin 2.0.0.
 */
@Deprecated(since = "1.9.0", forRemoval = true)
@SuppressWarnings("removal")
public class JdbcProtocolBuilderBase {
    public JdbcProtocolBuilderBase() {}

    public JdbcProtocolBuilderUsernameStep url(@Nonnull String url) {
        return new JdbcProtocolBuilderUsernameStep(org.galaxio.gatling.jdbc.protocol.JdbcProtocolBuilderBase.url(url));
    }

    public JdbcProtocolBuilder hikariConfig(HikariConfig cfg) {
        return new JdbcProtocolBuilder(org.galaxio.gatling.jdbc.protocol.JdbcProtocolBuilderBase.hikariConfig(cfg));
    }
}
