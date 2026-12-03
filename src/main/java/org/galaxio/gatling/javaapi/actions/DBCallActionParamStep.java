package org.galaxio.gatling.javaapi.actions;

import java.util.Map;
import org.galaxio.gatling.javaapi.internal.Utils;
import org.galaxio.gatling.jdbc.actions.actions.DBCallActionParamsStep;

public class DBCallActionParamStep {
  private final DBCallActionParamsStep wrapped;

  public DBCallActionParamStep(DBCallActionParamsStep wrapped) {
    this.wrapped = wrapped;
  }

  public DBCallActionBuilder params(Map<String, Object> values) {
    return new DBCallActionBuilder(wrapped.params(Utils.getSeq(values)));
  }
}
