package org.galaxio.gatling.javaapi.internal;

import static scala.jdk.javaapi.CollectionConverters.asScala;

import io.gatling.commons.validation.Validation;
import io.gatling.core.session.Session;
import io.gatling.javaapi.core.internal.Expressions;

import scala.Function1;
import scala.Tuple2;
import scala.collection.immutable.Seq;

import java.util.Map;

public final class Utils {
    public static Seq<Tuple2<String, Function1<Session, Validation<Object>>>> getSeq(Map<String, Object> values) {
        return asScala(
                        values.entrySet().stream()
                                .map(
                                        pair -> {
                                            Object value = pair.getValue();
                                            Function1<Session, Validation<Object>> expr;
                                            if (value instanceof String) {
                                                // String values may contain Gatling EL expressions (e.g. "#{sessionVar}"),
                                                // so resolve them through the EL engine.
                                                expr = Expressions.toExpression((String) value, Object.class);
                                            } else {
                                                // Non-string values (int, long, boolean, UUID, Timestamp, etc.) must be
                                                // kept as-is to preserve the original Java type for correct JDBC binding.
                                                expr = Expressions.toStaticValueExpression(value);
                                            }
                                            return Tuple2.apply(pair.getKey(), expr);
                                        })
                                .toList()
                                .stream()
                                .toList())
                .toSeq();
    }
}
