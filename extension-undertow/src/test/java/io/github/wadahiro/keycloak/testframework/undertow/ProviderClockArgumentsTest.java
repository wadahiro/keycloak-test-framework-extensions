package io.github.wadahiro.keycloak.testframework.undertow;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ProviderClockArgumentsTest {
    @AfterEach void clear() {
        System.clearProperty("kctf.provider-clock");
    }

    @Test void theChildRewritesProvidersUnlessTurnedOff() {
        assertTrue(UndertowProcessServer.providerClockArguments().contains("-Dkctf.provider-clock=true"));
        System.setProperty("kctf.provider-clock", "false");
        assertTrue(UndertowProcessServer.providerClockArguments().contains("-Dkctf.provider-clock=false"));
    }
}
