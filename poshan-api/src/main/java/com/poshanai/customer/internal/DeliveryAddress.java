package com.poshanai.customer.internal;

import com.poshanai.customer.AddressInput;
import com.poshanai.customer.Coordinates;
import com.poshanai.market.PostalAddress;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(schema = "customer", name = "delivery_address")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DeliveryAddress extends AssignedIdEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    /** The Monday of the first service week this address is used for. */
    @Column(name = "valid_from_week", nullable = false, updatable = false)
    private LocalDate validFromWeek;

    /** The country code of the market. */
    @Column(nullable = false)
    private String market;

    @Column(name = "recipient_name", nullable = false)
    private String recipientName;

    @Column(nullable = false)
    private String street;

    @Column(name = "house_number", nullable = false)
    private String houseNumber;

    @Column(nullable = false)
    private String postcode;

    @Column(nullable = false)
    private String city;

    private String region;

    @Column(nullable = false)
    private String phone;

    @Column(nullable = false)
    private String instructions;

    @Column(name = "unattended_allowed", nullable = false)
    private boolean unattendedAllowed;

    private BigDecimal latitude;

    private BigDecimal longitude;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    public DeliveryAddress(UUID userId, LocalDate validFromWeek, Instant now) {
        super(Ids.newId());
        this.userId = userId;
        this.validFromWeek = validFromWeek;
        this.createdAt = now;
    }

    public void write(AddressInput input, Coordinates coordinates, Instant now) {
        this.market = input.market();
        this.recipientName = input.recipientName().strip();
        this.street = input.place().street();
        this.houseNumber = input.place().houseNumber();
        this.postcode = input.place().postcode();
        this.city = input.place().city();
        this.region = input.place().region();
        this.phone = input.phone().strip();
        this.instructions =
                input.instructions() == null ? "" : input.instructions().strip();
        this.unattendedAllowed = input.unattendedAllowed();
        this.latitude = coordinates == null ? null : coordinates.latitude();
        this.longitude = coordinates == null ? null : coordinates.longitude();
        this.updatedAt = now;
    }

    public PostalAddress place() {
        return new PostalAddress(street, houseNumber, postcode, city, region);
    }

    public boolean isVerified() {
        return latitude != null;
    }
}
