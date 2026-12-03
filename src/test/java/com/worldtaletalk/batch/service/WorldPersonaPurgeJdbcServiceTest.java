package com.worldtaletalk.batch.service;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/**
 * purgeWorld / purgePersona 는 REQUIRES_NEW 로 바로 커밋되므로 테스트 트랜잭션 롤백이 통하지 않는다.
 * 더미 데이터를 지우지 않도록 테스트가 직접 만든 세계관/페르소나만 삭제한다.
 */
@Slf4j
@SpringBootTest
class WorldPersonaPurgeJdbcServiceTest {
    @Autowired private WorldPersonaPurgeJdbcService worldPersonaPurgeJdbcService;
    @Autowired private NamedParameterJdbcTemplate jdbc;

    // purgeWorld 는 통계용으로 deleted_worlds 에 행을 남기고 바로 커밋하므로 테스트가 남긴 행을 치운다
    @AfterEach
    void cleanUpDeletedWorlds() {
        jdbc.update("DELETE FROM deleted_worlds WHERE name = 'purge-test-world'", new MapSqlParameterSource());
    }

    @Test
    void purgeWorld() {
        Long worldId = insertWorld();
        Long personaId = insertPersona(worldId);

        worldPersonaPurgeJdbcService.purgeWorld(worldId);

        assertEquals(0, count("worlds", "id", worldId));
        assertEquals(0, count("personas", "id", personaId));
    }

    @Test
    void purgePersona() {
        Long worldId = insertWorld();
        Long personaId = insertPersona(worldId);

        worldPersonaPurgeJdbcService.purgePersona(personaId);

        assertEquals(0, count("personas", "id", personaId));
        assertEquals(1, count("worlds", "id", worldId)); // 세계관은 남아 있어야 한다

        worldPersonaPurgeJdbcService.purgeWorld(worldId); // 테스트가 만든 세계관 정리
    }

    @Test
    void findExpiredWorldIds() {
        worldPersonaPurgeJdbcService.findExpiredWorldIds(LocalDateTime.now()).forEach(w ->
                log.info("만료된 worldId : {}", w));
    }

    @Test
    void findExpiredPersonaIds() {
        worldPersonaPurgeJdbcService.findExpiredPersonaIds(LocalDateTime.now()).forEach(p ->
                log.info("만료된 personaId : {}", p));
    }

    private Long insertWorld() {
        return jdbc.queryForObject("""
                INSERT INTO worlds (name, genre, description, setting_text, target_turn, is_active, rating_avg, play_count)
                VALUES ('purge-test-world', 'FANTASY', 'purge test', 'purge test setting', 10, true, 0, 0)
                RETURNING id
                """, new MapSqlParameterSource(), Long.class);
    }

    private Long insertPersona(Long worldId) {
        return jdbc.queryForObject("""
                INSERT INTO personas (world_id, name, description, background, is_active)
                VALUES (:worldId, 'purge-test-persona', 'purge test', 'purge test background', true)
                RETURNING id
                """, new MapSqlParameterSource("worldId", worldId), Long.class);
    }

    private int count(String table, String column, Long id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + column + " = :id",
                new MapSqlParameterSource("id", id), Integer.class);
    }
}
