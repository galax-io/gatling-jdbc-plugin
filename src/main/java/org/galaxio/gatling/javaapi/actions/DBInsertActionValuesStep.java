package org.galaxio.gatling.javaapi.actions;

import java.util.Map;
import org.galaxio.gatling.javaapi.internal.Utils;

public class DBInsertActionValuesStep {
  private final org.galaxio.gatling.jdbc.actions.actions.DBInsertActionValuesStep wrapped;

  public DBInsertActionValuesStep(
      org.galaxio.gatling.jdbc.actions.actions.DBInsertActionValuesStep wrapped) {
    this.wrapped = wrapped;
  }

  public DBInsertActionBuilder values(Map<String, Object> vals) {
    return new DBInsertActionBuilder(wrapped.values(Utils.getSeq(vals)));
  }
}
