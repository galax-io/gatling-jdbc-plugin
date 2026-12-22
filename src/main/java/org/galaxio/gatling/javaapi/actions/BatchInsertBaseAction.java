package org.galaxio.gatling.javaapi.actions;

import java.util.Map;

/**
 * @deprecated the {@code org.galaxio.gatling.javaapi} facade will be replaced by
 *             {@code org.galaxio.gatling.jdbc.javaapi} in gatling-jdbc-plugin 2.0.0.
 */
@Deprecated(since = "1.9.0", forRemoval = true)
@SuppressWarnings("removal")
public class BatchInsertBaseAction implements BatchAction {
    private final org.galaxio.gatling.jdbc.actions.actions.BatchInsertBaseAction wrapped;

    public BatchInsertBaseAction(org.galaxio.gatling.jdbc.actions.actions.BatchInsertBaseAction batchInsertBaseAction){
        this.wrapped = batchInsertBaseAction;
    }

    public BatchInsertAction values(Map<String, Object> ps){
        return new BatchInsertAction(BatchInsertAction.toScala(wrapped.tableName(), ps, wrapped.columns()));
    }

}
