package com.poshanai.partner.internal;

import com.poshanai.market.PostalAddress;
import com.poshanai.partner.NewKitchen;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(schema = "partner", name = "kitchen")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Kitchen extends AssignedIdEntity {

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private UUID organisationId;

    @Column(nullable = false)
    private String name;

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
    private String facilities;

    @Column(name = "area_id", nullable = false)
    private UUID areaId;

    /** Allergens handled on site, for the warning on the label. */
    @ElementCollection
    @CollectionTable(schema = "partner", name = "kitchen_allergen", joinColumns = @JoinColumn(name = "kitchen_id"))
    @Column(name = "allergen", nullable = false)
    private Set<String> allergens = new HashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Version
    private Long version;

    public Kitchen(UUID organisationId, UUID areaId, NewKitchen kitchen, Instant now) {
        super(Ids.newId());
        this.organisationId = organisationId;
        this.areaId = areaId;
        this.name = kitchen.name().strip();
        this.street = kitchen.place().street();
        this.houseNumber = kitchen.place().houseNumber();
        this.postcode = kitchen.place().postcode();
        this.city = kitchen.place().city();
        this.region = kitchen.place().region();
        this.phone = kitchen.phone().strip();
        this.facilities =
                kitchen.facilities() == null ? "" : kitchen.facilities().strip();
        kitchen.allergens().forEach(allergen -> this.allergens.add(allergen.name()));
        this.createdAt = now;
    }

    public PostalAddress place() {
        return new PostalAddress(street, houseNumber, postcode, city, region);
    }
}
