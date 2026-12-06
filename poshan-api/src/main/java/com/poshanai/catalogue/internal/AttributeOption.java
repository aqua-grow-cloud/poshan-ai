package com.poshanai.catalogue.internal;

import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One value an attribute can take, such as "High". */
@Entity
@Table(schema = "catalogue", name = "attribute_option")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AttributeOption extends AssignedIdEntity {

    @Column(name = "attribute_id", nullable = false, updatable = false)
    private UUID attributeId;

    @Column(nullable = false)
    private String label;

    @Column(nullable = false)
    private int position;

    @Version
    private Long version;

    private AttributeOption(UUID attributeId, String label, int position) {
        super(Ids.newId());
        this.attributeId = attributeId;
        this.label = label;
        this.position = position;
    }

    public static AttributeOption create(UUID attributeId, String label, int position) {
        return new AttributeOption(attributeId, label, position);
    }

    public void place(String newLabel, int newPosition) {
        this.label = newLabel;
        this.position = newPosition;
    }
}
