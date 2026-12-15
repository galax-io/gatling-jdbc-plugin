package org.galaxio.gatling.javaapi.protocol;

import io.gatling.javaapi.core.ProtocolBuilder;
import scala.jdk.javaapi.DurationConverters;

import java.time.Duration;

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
