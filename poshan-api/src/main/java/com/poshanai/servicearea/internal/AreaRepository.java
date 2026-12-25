package com.poshanai.servicearea.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface AreaRepository extends Repository<Area, UUID> {

    Area save(Area area);

    Optional<Area> findById(UUID id);

    List<Area> findAllByOrderByName();

    @Query("select a from Area a join a.postcodes p where p = :postcode")
    Optional<Area> findByPostcode(@Param("postcode") String postcode);

    @Query("select a from Area a join a.postcodes p where p in :postcodes")
    List<Area> findByPostcodes(@Param("postcodes") Collection<String> postcodes);
}
