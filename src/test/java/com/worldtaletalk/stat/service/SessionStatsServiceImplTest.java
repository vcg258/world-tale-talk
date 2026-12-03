package com.worldtaletalk.stat.service;

import com.worldtaletalk.session.dto.StorySessionsDTO;
import com.worldtaletalk.session.service.StorySessionsService;
import com.worldtaletalk.stat.dto.SessionStatLogsDTO;
import com.worldtaletalk.stat.dto.SessionStatSnapshotsDTO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;

@Slf4j
@Transactional
@SpringBootTest
class SessionStatsServiceImplTest {
    @Autowired private SessionStatsService sessionStatsService;
    @Autowired private StorySessionsService storySessionsService;
    @PersistenceContext private EntityManager em;

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    @Test
    void addStatLog() {
        // 더미: 1번 세션 현재 스탯 13, 3, 6, 7, 5
        SessionStatLogsDTO statLogsDTO = SessionStatLogsDTO.builder()
                .turn(20)
                .wisdomDelta(22)
                .strengthDelta(30)
                .agilityDelta(27)
                .charismaDelta(25)
                .luckDelta(30)
                .storySessionId(1L)
                .build();

        SessionStatLogsDTO saved = sessionStatsService.addStatLog(statLogsDTO);
        flushAndClear();

        assertNotNull(saved.getId());
        assertEquals(1L, saved.getStorySessionId());
        assertEquals(20, saved.getTurn());
        Map<String, Integer> stats = sessionStatsService.getCurrentStats(1L);
        assertEquals(13 + 22, stats.get("wisdom"));
        assertEquals(3 + 30, stats.get("strength"));
        assertEquals(6 + 27, stats.get("agility"));
        assertEquals(7 + 25, stats.get("charisma"));
        assertEquals(5 + 30, stats.get("luck"));
    }

    @Test
    void getCurrentStats() {
        // 페르소나 기본 스탯(9, 3, 5, 6, 4) + 1번 세션 스탯 로그 누적(4, 0, 1, 1, 1)
        Map<String, Integer> stats = sessionStatsService.getCurrentStats(1L);

        assertEquals(13, stats.get("wisdom"));
        assertEquals(3, stats.get("strength"));
        assertEquals(6, stats.get("agility"));
        assertEquals(7, stats.get("charisma"));
        assertEquals(5, stats.get("luck"));
    }

    @Test
    void getCurrentStats_sessionNotFound() {
        assertThrows(NoSuchElementException.class, () -> sessionStatsService.getCurrentStats(999L));
    }

    @Test
    void addSnapshot() {
        // 더미 세션은 모두 스냅샷이 있으므로(unique) 스냅샷이 없는 새 세션을 만들어서 생성한다
        Long newSessionId = storySessionsService.createStorySession(StorySessionsDTO.builder()
                .userId(3L).worldId(1L).personaId(1L).build());

        SessionStatSnapshotsDTO snapshot = sessionStatsService.addSnapshot(newSessionId);
        flushAndClear();

        // 스탯 로그가 없는 새 세션이므로 스냅샷은 페르소나 기본 스탯(9, 3, 5, 6, 4)과 같다
        SessionStatSnapshotsDTO saved = sessionStatsService.getSnapshot(newSessionId);
        assertEquals(snapshot.getId(), saved.getId());
        assertEquals(newSessionId, saved.getStorySessionId());
        assertEquals(9, saved.getWisdom());
        assertEquals(3, saved.getStrength());
        assertEquals(5, saved.getAgility());
        assertEquals(6, saved.getCharisma());
        assertEquals(4, saved.getLuck());
    }

    @Test
    void modifySummary() {
        sessionStatsService.modifySummary(1L, "test");
        flushAndClear();

        assertEquals("test", sessionStatsService.getSnapshot(1L).getStorySummary());
    }

    @Test
    void modifySummary_noSnapshot() {
        assertThrows(NoSuchElementException.class, () -> sessionStatsService.modifySummary(999L, "test"));
    }
}
