package org.galaxio.gatling.javaapi.protocol;

import scala.jdk.javaapi.DurationConverters;

import java.time.Duration;

/**
 * @deprecated the {@code org.galaxio.gatling.javaapi} facade will be replaced by
 *             {@code org.galaxio.gatling.jdbc.javaapi} in gatling-jdbc-plugin 2.0.0.
 */
@Deprecated(since = "1.9.0", forRemoval = true)
@SuppressWarnings("removal")
public class JdbcProtocolBuilderConnectionSettingsStep {
    private final org.galaxio.gatling.jdbc.protocol.JdbcProtocolBuilderConnectionSettingsStep wrapped;

    public JdbcProtocolBuilderConnectionSettingsStep(org.galaxio.gatling.jdbc.protocol.JdbcProtocolBuilderConnectionSettingsStep jdbcProtocolBuilderConnectionSettingsStep){
        this.wrapped = jdbcProtocolBuilderConnectionSettingsStep;
    }

    public JdbcProtocolBuilder protocolBuilder(){
        return new JdbcProtocolBuilder(wrapped.protocolBuilder());
    }

    public JdbcProtocolBuilderConnectionSettingsStep maximumPoolSize(int newValue){
        return new JdbcProtocolBuilderConnectionSettingsStep(wrapped.maximumPoolSize(newValue));
    }

    public JdbcProtocolBuilderConnectionSettingsStep minimumIdleConnections(int newValue){
        return new JdbcProtocolBuilderConnectionSettingsStep(wrapped.minimumIdleConnections(newValue));
    }

    public JdbcProtocolBuilderConnectionSettingsStep blockingPoolSize(int newValue){
        return new JdbcProtocolBuilderConnectionSettingsStep(wrapped.blockingPoolSize(newValue));
    }

    public JdbcProtocolBuilderConnectionSettingsStep connectionTimeout(Duration newValue){
        return new JdbcProtocolBuilderConnectionSettingsStep(wrapped.connectionTimeout(DurationConverters.toScala(newValue)));
    }

    public JdbcProtocolBuilderConnectionSettingsStep queryTimeout(Duration newValue){
        return new JdbcProtocolBuilderConnectionSettingsStep(wrapped.queryTimeout(DurationConverters.toScala(newValue)));
    }
}
