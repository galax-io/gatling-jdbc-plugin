package org.galaxio.gatling.javaapi.actions;

import io.gatling.javaapi.core.ActionBuilder;

/**
 * @deprecated the {@code org.galaxio.gatling.javaapi} facade will be replaced by
 *             {@code org.galaxio.gatling.jdbc.javaapi} in gatling-jdbc-plugin 2.0.0.
 */
@Deprecated(since = "1.9.0", forRemoval = true)
@SuppressWarnings("removal")
public class DBInsertActionBuilder implements ActionBuilder {
    private final org.galaxio.gatling.jdbc.actions.actions.DBInsertActionBuilder wrapped;

    public DBInsertActionBuilder(org.galaxio.gatling.jdbc.actions.actions.DBInsertActionBuilder dbInsertActionBuilder){
        this.wrapped = dbInsertActionBuilder;
    }

    @Override
    public io.gatling.core.action.builder.ActionBuilder asScala() {
        return this.wrapped;
    }
}
