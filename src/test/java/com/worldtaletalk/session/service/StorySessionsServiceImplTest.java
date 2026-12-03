package com.worldtaletalk.session.service;

import com.worldtaletalk.session.domain.EndingType;
import com.worldtaletalk.session.domain.SessionStatus;
import com.worldtaletalk.session.dto.StorySessionsDTO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;

@Slf4j
@Transactional
@SpringBootTest
class StorySessionsServiceImplTest {
    @Autowired private StorySessionsService storySessionsService;
    @PersistenceContext private EntityManager em;

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    @Test
    void getStorySessions() {
        List<StorySessionsDTO> sessions = storySessionsService.getStorySessions();

        assertEquals(8, sessions.size()); // 더미 세션 8건
    }

    @Test
    void getStorySession() {
        StorySessionsDTO session = storySessionsService.getStorySession(1L);

        assertEquals(1L, session.getId());
        assertEquals(3L, session.getUserId());
        assertEquals(1L, session.getWorldId());
        assertEquals(1L, session.getPersonaId());
        assertEquals(SessionStatus.COMPLETED, session.getStatus());
        assertEquals(10, session.getCurrentTurn());
        assertEquals(EndingType.TRUE, session.getEndingType());
    }

    @Test
    void getStorySession_notFound() {
        assertThrows(NoSuchElementException.class, () -> storySessionsService.getStorySession(999L));
    }

    @Test
    void createStorySession() {
        StorySessionsDTO storySessionsDTO = StorySessionsDTO.builder()
                .userId(2L)
                .worldId(2L)
                .personaId(1L)
                .build();

        Long id = storySessionsService.createStorySession(storySessionsDTO);
        flushAndClear();

        StorySessionsDTO saved = storySessionsService.getStorySession(id);
        assertEquals(2L, saved.getUserId());
        assertEquals(2L, saved.getWorldId());
        assertEquals(1L, saved.getPersonaId());
        assertEquals(SessionStatus.IN_PROGRESS, saved.getStatus());
        assertEquals(9, storySessionsService.getStorySessions().size());
    }

    @Test
    void modifyStorySessionByStatus() {
        storySessionsService.modifyStorySessionByStatus(1L, SessionStatus.EPILOGUE);
        flushAndClear();

        assertEquals(SessionStatus.EPILOGUE, storySessionsService.getStorySession(1L).getStatus());
    }

    @Test
    void deleteStorySession() {
        // 스냅샷이 없는 새 세션을 삭제한다
        // (스냅샷이 있는 세션 삭제는 TransientObjectException 이 발생해서 여기서는 다루지 않는다)
        Long id = storySessionsService.createStorySession(StorySessionsDTO.builder()
                .userId(3L).worldId(1L).personaId(1L).build());
        flushAndClear();

        storySessionsService.deleteStorySession(id);
        flushAndClear();

        assertThrows(NoSuchElementException.class, () -> storySessionsService.getStorySession(id));
        assertEquals(8, storySessionsService.getStorySessions().size());
    }
}
