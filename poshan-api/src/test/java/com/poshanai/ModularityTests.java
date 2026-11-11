package com.poshanai;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/**
 * Fails the build when a module depends on another module's internals or when modules form a cycle.
 * The allowed dependencies are drawn in docs/c4/03-component-api.md.
 */
class ModularityTests {

    private final ApplicationModules modules = ApplicationModules.of(PoshanApiApplication.class);

    @Test
    void modulesRespectTheirBoundaries() {
        modules.verify();
    }
}
