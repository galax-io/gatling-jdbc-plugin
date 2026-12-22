package org.galaxio.gatling.javaapi.protocol;

import io.gatling.javaapi.core.ProtocolBuilder;
import scala.jdk.javaapi.DurationConverters;

import java.time.Duration;

/**
 * @deprecated the {@code org.galaxio.gatling.javaapi} facade will be replaced by
 *             {@code org.galaxio.gatling.jdbc.javaapi} in gatling-jdbc-plugin 2.0.0.
 */
@Deprecated(since = "1.9.0", forRemoval = true)
@SuppressWarnings("removal")
public class JdbcProtocolBuilder implements ProtocolBuilder {
    private final org.galaxio.gatling.jdbc.protocol.JdbcProtocolBuilder wrapped;

    public JdbcProtocolBuilder(org.galaxio.gatling.jdbc.protocol.JdbcProtocolBuilder jdbcProtocolBuilder){
        this.wrapped = jdbcProtocolBuilder;
    }

    public JdbcProtocolBuilder queryTimeout(Duration newValue){
        return new JdbcProtocolBuilder(wrapped.queryTimeout(DurationConverters.toScala(newValue)));
    }

    public JdbcProtocolBuilder blockingPoolSize(int newValue){
        return new JdbcProtocolBuilder(wrapped.blockingPoolSize(newValue));
    }

    @Override
    public io.gatling.core.protocol.Protocol protocol() {
        return wrapped.build();
    }
}
