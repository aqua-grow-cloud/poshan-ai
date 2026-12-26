package com.poshanai.customer.api;

import com.poshanai.customer.AddressInput;
import com.poshanai.customer.AddressService;
import com.poshanai.customer.AddressView;
import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.market.PostalAddress;
import com.poshanai.platform.ConditionalOnCommercial;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me/addresses")
@ConditionalOnCommercial
@RequiredArgsConstructor
class AddressController {

    record AddressRequest(
            @NotBlank @Size(max = 2) String market,
            @NotBlank @Size(max = 100) String recipientName,
            @NotBlank @Size(max = 120) String street,
            @NotBlank @Size(max = 80) String houseNumber,
            @NotBlank @Size(max = 10) String postcode,
            @NotBlank @Size(max = 80) String city,
            @Size(max = 80) @Schema(nullable = true) String region,
            @NotBlank @Size(max = 30) String phone,
            @Size(max = 300) @Schema(nullable = true) String instructions,
            boolean unattendedAllowed) {

        @Override
        public String toString() {
            return "AddressRequest[hidden]";
        }
    }

    private final CallerAccounts callerAccounts;
    private final AddressService addressService;

    @GetMapping
    List<AddressView> myAddresses(Authentication authentication) {
        return addressService.mine(callerAccounts.of(authentication));
    }

    @PutMapping
    AddressView saveAddress(Authentication authentication, @Valid @RequestBody AddressRequest request) {
        return addressService.save(
                callerAccounts.of(authentication),
                new AddressInput(
                        request.market(),
                        request.recipientName(),
                        new PostalAddress(
                                request.street(),
                                request.houseNumber(),
                                request.postcode(),
                                request.city(),
                                request.region()),
                        request.phone(),
                        request.instructions(),
                        request.unattendedAllowed()));
    }
}
