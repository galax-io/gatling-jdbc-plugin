package org.galaxio.gatling.javaapi.actions;

import io.gatling.commons.validation.Validation;
import io.gatling.core.session.Session;
import java.util.Map;
import org.galaxio.gatling.javaapi.internal.Utils;
import org.galaxio.gatling.jdbc.actions.actions.Columns;
import scala.Function1;

public class BatchInsertAction implements BatchAction {

  public org.galaxio.gatling.jdbc.actions.actions.BatchInsertAction wrapped;

  public BatchInsertAction(
      org.galaxio.gatling.jdbc.actions.actions.BatchInsertAction batchInsertAction) {
    this.wrapped = batchInsertAction;
  }

  public static org.galaxio.gatling.jdbc.actions.actions.BatchInsertAction toScala(
      Function1<Session, Validation<String>> tableName,
      Map<String, Object> values,
      Columns columns) {
    return new org.galaxio.gatling.jdbc.actions.actions.BatchInsertAction(
        tableName, columns, Utils.getSeq(values));
  }
}
