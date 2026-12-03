package org.galaxio.performance.jdbc.test;

import static io.gatling.javaapi.core.OpenInjectionStep.atOnceUsers;

import io.gatling.javaapi.core.Simulation;

import org.galaxio.performance.jdbc.test.scenarios.JdbcBasicSimulation;

public class JdbcDebugTest extends Simulation {
    {
        setUp(JdbcBasicSimulation.scn.injectOpen(atOnceUsers(1))).protocols(JdbcProtocol.dataBase);
    }
}
