package com.poshanai.servicearea.internal;

import com.poshanai.platform.Ids;
import com.poshanai.servicearea.PostcodeDemandView;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Interest in postcodes without service. Plain SQL because JPA has no atomic insert-or-add. */
@Component
@RequiredArgsConstructor
public class OpeningRequests {

    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    public void count(String market, String postcode) {
        jdbcTemplate.update(
                "INSERT INTO servicearea.postcode_interest AS i (market, postcode, requests) VALUES (?, ?, 1)"
                        + " ON CONFLICT (market, postcode) DO UPDATE SET requests = i.requests + 1",
                market,
                postcode);
    }

    public List<PostcodeDemandView> demand() {
        return jdbcTemplate.query(
                "SELECT market, postcode, requests FROM servicearea.postcode_interest"
                        + " ORDER BY requests DESC, market, postcode LIMIT 200",
                (row, number) -> new PostcodeDemandView(row.getString(1), row.getString(2), row.getLong(3)));
    }

    public void remember(UUID userId, String market, String postcode) {
        jdbcTemplate.update(
                "INSERT INTO servicearea.opening_request (id, user_id, market, postcode, created_at) VALUES (?, ?, ?, ?, ?)"
                        + " ON CONFLICT ON CONSTRAINT opening_request_once DO NOTHING",
                Ids.newId(),
                userId,
                market,
                postcode,
                Timestamp.from(clock.instant()));
    }

    public List<UUID> waitingIn(UUID areaId) {
        return jdbcTemplate.queryForList(
                "SELECT DISTINCT r.user_id FROM servicearea.opening_request r"
                        + " JOIN servicearea.area_postcode p ON p.market = r.market AND p.postcode = r.postcode"
                        + " WHERE p.area_id = ?",
                UUID.class,
                areaId);
    }
}
