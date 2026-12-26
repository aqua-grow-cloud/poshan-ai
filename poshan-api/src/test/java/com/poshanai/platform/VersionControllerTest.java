package com.poshanai.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.poshanai.platform.PoshanProperties.Commercial;
import com.poshanai.platform.PoshanProperties.Commercial.AddressLookup;
import com.poshanai.platform.PoshanProperties.Commercial.PaymentProvider;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class VersionControllerTest {

    @Test
    void onlyACommercialServiceWithPretendPaymentsIsABeta() {
        assertThat(isBeta(true, PaymentProvider.FAKE)).isTrue();
        assertThat(isBeta(true, PaymentProvider.DISABLED)).isFalse();
        assertThat(isBeta(false, PaymentProvider.FAKE)).isFalse();
    }

    private static boolean isBeta(boolean enabled, PaymentProvider paymentProvider) {
        PoshanProperties properties = mock(PoshanProperties.class);
        when(properties.build()).thenReturn(new PoshanProperties.Build("dev", "unknown"));
        when(properties.commercial())
                .thenReturn(new Commercial(
                        enabled, "a@b.test", AddressLookup.DISABLED, paymentProvider, "Seller", Duration.ofMinutes(1)));
        return new VersionController(properties).version().beta();
    }
}
