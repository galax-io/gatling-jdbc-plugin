package org.galaxio.gatling.javaapi.actions;

import io.gatling.javaapi.core.ActionBuilder;
import org.galaxio.gatling.javaapi.internal.Utils;

import java.util.Map;

/**
 * A call with the text written by the user, see {@code DBBaseAction.rawCall(String)}.
 *
 * <p>{@code params(Map)} and {@code outParams(Map)} are optional, and each replaces the earlier
 * one. The text sets the position of every argument, so the order of the {@code Map} does not
 * matter here, and {@code Map.of} is fine.
 *
 * @deprecated the {@code org.galaxio.gatling.javaapi} facade will be replaced by
 *             {@code org.galaxio.gatling.jdbc.javaapi} in gatling-jdbc-plugin 2.0.0.
 */
@Deprecated(since = "1.9.0", forRemoval = true)
@SuppressWarnings("removal")
public final class RawCallActionBuilder implements ActionBuilder {
    private final org.galaxio.gatling.jdbc.actions.actions.RawCallActionBuilder wrapped;

    public RawCallActionBuilder(org.galaxio.gatling.jdbc.actions.actions.RawCallActionBuilder wrapped) {
        this.wrapped = wrapped;
    }

    /**
     * The IN values, bound by the name in braces in the text of the call.
     *
     * <p>A {@code String} value may hold a Gatling EL expression ({@code "#{userId}"}); any other
     * value is bound as it is.
     *
     * @param values map of parameter name to value
     * @return a new builder with the IN values configured
     */
    public RawCallActionBuilder params(Map<String, Object> values) {
        return new RawCallActionBuilder(wrapped.params(Utils.getSeq(values)));
    }

    /**
     * The OUT parameters, bound by the name in braces in the text of the call.
     *
     * <p>Each entry maps a parameter name to its SQL type constant from {@link java.sql.Types}.
     * After the call the value of each is stored in the Gatling session under the same name.
     *
     * @param params map of parameter name to {@link java.sql.Types} constant
     * @return a new builder with the OUT parameters configured
     */
    public RawCallActionBuilder outParams(Map<String, Integer> params) {
        return new RawCallActionBuilder(wrapped.outParams(DBCallActionBuilder.toOutSeq(params)));
    }

    @Override
    public io.gatling.core.action.builder.ActionBuilder asScala() {
        return this.wrapped;
    }
}
