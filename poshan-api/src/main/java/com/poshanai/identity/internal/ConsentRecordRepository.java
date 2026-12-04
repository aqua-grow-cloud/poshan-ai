package com.poshanai.identity.internal;

import com.poshanai.identity.ConsentType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface ConsentRecordRepository extends Repository<ConsentRecord, UUID> {

    ConsentRecord save(ConsentRecord record);

    Optional<ConsentRecord> findFirstByUserIdAndTypeAndTextVersionAndWithdrawnAtIsNullOrderByGrantedAtDesc(
            UUID userId, ConsentType type, String textVersion);

    boolean existsByUserIdAndTypeAndTextVersionAndWithdrawnAtIsNull(UUID userId, ConsentType type, String textVersion);
}
