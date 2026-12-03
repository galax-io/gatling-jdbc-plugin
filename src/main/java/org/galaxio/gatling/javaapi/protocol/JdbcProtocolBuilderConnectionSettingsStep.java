package org.galaxio.gatling.javaapi.protocol;

import scala.jdk.javaapi.DurationConverters;

import java.time.Duration;

public class JdbcProtocolBuilderConnectionSettingsStep {
    private final org.galaxio.gatling.jdbc.protocol.JdbcProtocolBuilderConnectionSettingsStep
            wrapped;

    public JdbcProtocolBuilderConnectionSettingsStep(
            org.galaxio.gatling.jdbc.protocol.JdbcProtocolBuilderConnectionSettingsStep
                    jdbcProtocolBuilderConnectionSettingsStep) {
        this.wrapped = jdbcProtocolBuilderConnectionSettingsStep;
    }

    public JdbcProtocolBuilder protocolBuilder() {
        return new JdbcProtocolBuilder(wrapped.protocolBuilder());
    }

    public JdbcProtocolBuilderConnectionSettingsStep maximumPoolSize(int newValue) {
        return new JdbcProtocolBuilderConnectionSettingsStep(wrapped.maximumPoolSize(newValue));
    }

    public JdbcProtocolBuilderConnectionSettingsStep minimumIdleConnections(int newValue) {
        return new JdbcProtocolBuilderConnectionSettingsStep(
                wrapped.minimumIdleConnections(newValue));
    }

    public JdbcProtocolBuilderConnectionSettingsStep blockingPoolSize(int newValue) {
        return new JdbcProtocolBuilderConnectionSettingsStep(wrapped.blockingPoolSize(newValue));
    }

    public JdbcProtocolBuilderConnectionSettingsStep connectionTimeout(Duration newValue) {
        return new JdbcProtocolBuilderConnectionSettingsStep(
                wrapped.connectionTimeout(DurationConverters.toScala(newValue)));
    }

    public JdbcProtocolBuilderConnectionSettingsStep queryTimeout(Duration newValue) {
        return new JdbcProtocolBuilderConnectionSettingsStep(
                wrapped.queryTimeout(DurationConverters.toScala(newValue)));
    }
}
