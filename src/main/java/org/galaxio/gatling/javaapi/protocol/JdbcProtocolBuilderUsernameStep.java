package org.galaxio.gatling.javaapi.protocol;

/**
 * @deprecated the {@code org.galaxio.gatling.javaapi} facade will be replaced by
 *             {@code org.galaxio.gatling.jdbc.javaapi} in gatling-jdbc-plugin 2.0.0.
 */
@Deprecated(since = "1.9.0", forRemoval = true)
@SuppressWarnings("removal")
public class JdbcProtocolBuilderUsernameStep {
    private final org.galaxio.gatling.jdbc.protocol.JdbcProtocolBuilderUsernameStep wrapped;

    public JdbcProtocolBuilderUsernameStep(org.galaxio.gatling.jdbc.protocol.JdbcProtocolBuilderUsernameStep jdbcProtocolBuilderUsernameStep){
        this.wrapped = jdbcProtocolBuilderUsernameStep;
    }

    public JdbcProtocolBuilderPasswordStep username(String newValue) {
        return new JdbcProtocolBuilderPasswordStep(wrapped.username(newValue));
    }
}
