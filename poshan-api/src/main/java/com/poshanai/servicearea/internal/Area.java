package com.poshanai.servicearea.internal;

import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.Ids;
import com.poshanai.servicearea.AreaStatus;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(schema = "servicearea", name = "area")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Area extends AssignedIdEntity {

    @Column(nullable = false)
    private String name;

    /** The country code of the market. */
    @Column(nullable = false, updatable = false)
    private String market;

    @Column(name = "time_zone", nullable = false, updatable = false)
    private String timeZone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AreaStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @ElementCollection
    @CollectionTable(schema = "servicearea", name = "area_postcode", joinColumns = @JoinColumn(name = "area_id"))
    @Getter(AccessLevel.NONE)
    private Set<AreaPostcode> postcodes = new HashSet<>();

    @Version
    private Long version;

    public Area(String market, String name, ZoneId timeZone, Set<String> postcodes, Instant now) {
        super(Ids.newId());
        this.market = market;
        this.name = name;
        this.timeZone = timeZone.getId();
        this.status = AreaStatus.PREPARING;
        this.postcodes.addAll(inMarket(postcodes));
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void replacePostcodes(Set<String> newPostcodes, Instant now) {
        this.postcodes.retainAll(inMarket(newPostcodes));
        this.postcodes.addAll(inMarket(newPostcodes));
        this.updatedAt = now;
    }

    public Set<String> getPostcodes() {
        return postcodes.stream().map(AreaPostcode::postcode).collect(Collectors.toSet());
    }

    private Set<AreaPostcode> inMarket(Set<String> codes) {
        return codes.stream().map(code -> new AreaPostcode(market, code)).collect(Collectors.toSet());
    }

    public void open(Instant now) {
        if (status == AreaStatus.OPEN) {
            throw new BusinessRuleViolationException("This area is already open.");
        }
        this.status = AreaStatus.OPEN;
        this.updatedAt = now;
    }

    public void close(Instant now) {
        if (status != AreaStatus.OPEN) {
            throw new BusinessRuleViolationException("Only an open area can be closed.");
        }
        this.status = AreaStatus.CLOSED;
        this.updatedAt = now;
    }

    public ZoneId zone() {
        return ZoneId.of(timeZone);
    }
}
