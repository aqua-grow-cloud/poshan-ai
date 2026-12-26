package com.poshanai.platform;

import static org.assertj.core.api.Assertions.assertThat;

import com.poshanai.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

/** The family pilot: the commercial service is off unless a deployment switches it on. */
class CommercialDisabledIT extends IntegrationTest {

    @Autowired
    private PoshanProperties poshanProperties;

    @Autowired
    private ApplicationContext applicationContext;

    @ParameterizedTest
    @ValueSource(
            strings = {
                "/api/v1/markets",
                "/api/v1/organisations",
                "/api/v1/operator/organisations",
                "/api/v1/registration/terms",
                "/api/v1/coverage?postcode=70173",
                "/api/v1/me/addresses",
                "/api/v1/me/permissions",
                "/api/v1/operator/areas",
                "/api/v1/operator/audit",
                "/api/v1/operator/parameters",
                "/api/v1/operator/verifications?status=SUBMITTED",
                "/api/v1/me/dietary-profile",
                "/api/v1/menu/plans",
                "/api/v1/me/subscriptions",
                "/api/v1/me/weeks/2027-01-04",
                "/api/v1/operator/cancellations",
                "/api/v1/operator/refunds",
                "/api/v1/kitchens/00000000-0000-0000-0000-000000000001/setup",
                "/api/v1/kitchens/00000000-0000-0000-0000-000000000001/proposals",
                "/api/v1/operator/cases",
                "/api/v1/operator/areas/00000000-0000-0000-0000-000000000001/allocation/2027-01-04",
                "/api/v1/organisations/00000000-0000-0000-0000-000000000001/runs",
                "/api/v1/organisations/00000000-0000-0000-0000-000000000001/statements",
                "/api/v1/operator/statements",
                "/api/v1/operator/areas/00000000-0000-0000-0000-000000000001/runs/2027-01-04",
                "/api/v1/operator/trace/boxes/ABCD"
            })
    void itsAddressesDoNotExist(String path) throws Exception {
        String operator = accessToken(REALM, "operator", "operator-test-only");

        assertThat(getWithBearer(path, operator).statusCode()).isEqualTo(404);
    }

    @Test
    void itsTimedWorkDoesNotRun() {
        assertThat(poshanProperties.commercial().enabled()).isFalse();
        assertThat(applicationContext.getBeansOfType(EventRetryJob.class)).isEmpty();
        assertThat(applicationContext.getBeansOfType(SchedulingConfig.class)).isEmpty();
    }
}
