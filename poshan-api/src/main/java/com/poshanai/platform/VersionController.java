package com.poshanai.platform;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Reports which release is running. Public, so the operator and {@code make verify} can ask a
 * deployment what it is without signing in. The values are baked into the image at release time;
 * local and test builds report {@code dev}. {@code commercial} tells the web app which screens this installation has
 * (ADR 0014); it needs to know before anybody signs in.
 */
@RestController
class VersionController {

    record VersionResponse(String version, String commit, boolean commercial) {}

    private final VersionResponse versionResponse;

    VersionController(PoshanProperties properties) {
        this.versionResponse = new VersionResponse(
                properties.build().version(),
                properties.build().commit(),
                properties.commercial().enabled());
    }

    @GetMapping("/api/v1/version")
    VersionResponse version() {
        return versionResponse;
    }
}
