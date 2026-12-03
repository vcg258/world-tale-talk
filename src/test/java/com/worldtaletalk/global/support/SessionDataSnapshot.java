package com.worldtaletalk.global.support;

import com.worldtaletalk.story.cache.StoryCacheService;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

/**
 * 스트리밍/채팅 메모리처럼 다른 스레드에서 바로 커밋되는 테스트는 테스트 트랜잭션 롤백이 통하지 않는다.
 * 테스트 전 세션 관련 데이터 상태를 기록해 두었다가 테스트 후 원래대로 되돌린다. (Redis 세션 캐시 포함)
 * 이 클래스를 쓰는 테스트 메서드는 트랜잭션 밖(NOT_SUPPORTED)에서 실행해야 복원이 실제로 커밋된다.
 */
public class SessionDataSnapshot {
    private static final List<String> APPEND_ONLY_TABLES =
            List.of("chat_messages", "session_stat_logs", "session_items", "session_stat_snapshots");

    private final JdbcTemplate jdbc;
    private final StoryCacheService storyCacheService;
    private final Map<String, Long> maxIds = new java.util.HashMap<>();
    private List<Map<String, Object>> sessions;
    private List<Map<String, Object>> items;

    private SessionDataSnapshot(JdbcTemplate jdbc, StoryCacheService storyCacheService) {
        this.jdbc = jdbc;
        this.storyCacheService = storyCacheService;
    }

    public static SessionDataSnapshot take(JdbcTemplate jdbc, StoryCacheService storyCacheService) {
        SessionDataSnapshot snapshot = new SessionDataSnapshot(jdbc, storyCacheService);
        for (String table : APPEND_ONLY_TABLES) {
            snapshot.maxIds.put(table, jdbc.queryForObject("SELECT COALESCE(MAX(id), 0) FROM " + table, Long.class));
        }
        snapshot.sessions = jdbc.queryForList(
                "SELECT id, status, current_turn, ending_type, running_summary, hidden_by_user FROM story_sessions");
        snapshot.items = jdbc.queryForList("SELECT id, is_active, dropped_at_turn FROM session_items");
        return snapshot;
    }

    public void restore() {
        // 테스트 중 새로 생긴 행 삭제 (자식 테이블 먼저)
        for (String table : APPEND_ONLY_TABLES) {
            jdbc.update("DELETE FROM " + table + " WHERE id > ?", maxIds.get(table));
        }
        for (Map<String, Object> item : items) {
            jdbc.update("UPDATE session_items SET is_active = ?, dropped_at_turn = ? WHERE id = ?",
                    item.get("is_active"), item.get("dropped_at_turn"), item.get("id"));
        }
        for (Map<String, Object> session : sessions) {
            jdbc.update("UPDATE story_sessions SET status = ?, current_turn = ?, ending_type = ?, running_summary = ?, hidden_by_user = ? WHERE id = ?",
                    session.get("status"), session.get("current_turn"), session.get("ending_type"),
                    session.get("running_summary"), session.get("hidden_by_user"), session.get("id"));
            storyCacheService.deleteSessionCache(((Number) session.get("id")).longValue());
        }
    }
}
