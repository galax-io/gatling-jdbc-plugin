package org.galaxio.gatling.javaapi.actions;

/**
 * @deprecated the {@code org.galaxio.gatling.javaapi} facade will be replaced by
 *             {@code org.galaxio.gatling.jdbc.javaapi} in gatling-jdbc-plugin 2.0.0.
 */
@Deprecated(since = "1.9.0", forRemoval = true)
@SuppressWarnings("removal")
public class BatchUpdateAction implements BatchAction {
    public org.galaxio.gatling.jdbc.actions.actions.BatchUpdateAction wrapped;
    public BatchUpdateAction(org.galaxio.gatling.jdbc.actions.actions.BatchUpdateAction batchUpdateAction){
        this.wrapped = batchUpdateAction;
    }
}
