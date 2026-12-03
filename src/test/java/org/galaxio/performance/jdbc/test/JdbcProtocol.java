package org.galaxio.performance.jdbc.test;

import static org.galaxio.gatling.javaapi.JdbcDsl.DB;

import org.galaxio.gatling.javaapi.protocol.JdbcProtocolBuilder;

public class JdbcProtocol {
    public static JdbcProtocolBuilder dataBase =
            DB().url("jdbc:h2:mem:test")
                    .username("sa")
                    .password("")
                    .maximumPoolSize(23)
                    .protocolBuilder();
}
