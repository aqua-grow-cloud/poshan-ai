package com.poshanai.platform;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Reports which release is running. Public, so the operator and {@code make verify} can ask a
 * deployment what it is without signing in. The values are baked into the image at release time;
 * local and test builds report {@code dev}. {@code commercial} tells the web app which screens this installation has
 * (ADR 0014); it needs to know before anybody signs in. {@code beta} means that payments are only pretended, so nothing
 * is really sold; every page then says so.
 */
@RestController
class VersionController {

    record VersionResponse(String version, String commit, boolean commercial, boolean beta) {}

    private final VersionResponse versionResponse;

    VersionController(PoshanProperties properties) {
        this.versionResponse = new VersionResponse(
                properties.build().version(),
                properties.build().commit(),
                properties.commercial().enabled(),
                properties.commercial().enabled()
                        && properties.commercial().paymentProvider()
                                == PoshanProperties.Commercial.PaymentProvider.FAKE);
    }

    @GetMapping("/api/v1/version")
    VersionResponse version() {
        return versionResponse;
    }
}
