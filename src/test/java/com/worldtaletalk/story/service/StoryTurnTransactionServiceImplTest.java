package com.worldtaletalk.story.service;

import com.worldtaletalk.inventory.dto.SessionItemsDTO;
import com.worldtaletalk.inventory.service.SessionItemsService;
import com.worldtaletalk.session.service.StorySessionsService;
import com.worldtaletalk.stat.dto.SessionStatLogsDTO;
import com.worldtaletalk.stat.service.SessionStatsService;
import com.worldtaletalk.story.cache.StoryCacheService;
import com.worldtaletalk.story.dto.ItemContext;
import com.worldtaletalk.story.dto.ItemEventType;
import com.worldtaletalk.story.dto.LlmItemEvent;
import com.worldtaletalk.story.dto.LlmTurnResult;
import com.worldtaletalk.story.dto.TurnProcessResult;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 더미 기준 2번 세션: IN_PROGRESS, 2턴, 세계관 목표 15턴, 아이템 '핏빛 묻은 단검' 보유
 */
@Slf4j
@Transactional
@SpringBootTest
class StoryTurnTransactionServiceImplTest {
    private static final long SESSION_ID = 2L;

    @Autowired private StoryTurnTransactionService storyTurnTransactionService;
    @Autowired private StorySessionsService storySessionsService;
    @Autowired private SessionStatsService sessionStatsService;
    @Autowired private SessionItemsService sessionItemsService;
    @Autowired private StoryCacheService storyCacheService;

    // 선택지 스탯 정보는 Redis 에 저장되고 Redis 는 롤백되지 않으므로 테스트 전후로 비운다
    @BeforeEach
    @AfterEach
    void clearCache() {
        storyCacheService.deleteSessionCache(SESSION_ID);
    }

    // Map.of 같은 불변 맵은 Redis(Jackson 타입 정보)에서 다시 읽을 수 없으므로 일반 Map 으로 저장한다
    private void cacheChoiceStats() {
        Map<String, Map<String, Integer>> stats = new HashMap<>();
        stats.put("choice1", new HashMap<>(Map.of("wisdom", 2)));
        stats.put("choice2", new HashMap<>(Map.of("agility", 1)));
        stats.put("choice3", new HashMap<>(Map.of("charisma", 1)));
        storyCacheService.saveChoiceStats(SESSION_ID, stats);
    }

    private int currentTurn() {
        return storySessionsService.getStorySession(SESSION_ID).getCurrentTurn();
    }

    private LlmTurnResult turnResult(LlmItemEvent itemEvent) {
        return LlmTurnResult.builder()
                .story("스토리 본문")
                .choices(List.of("choice1", "choice2", "choice3"))
                .statChanges(Map.of()) // 선택지 입력이면 빈 맵
                .statChangesByChoice(Map.of(
                        "choice1", Map.of("wisdom", 1),
                        "choice2", Map.of("agility", 1),
                        "choice3", Map.of("charisma", 1)
                ))
                .itemEvent(itemEvent)
                .endingFlag(false)
                .hiddenEventFlag(false)
                .build();
    }

    @Test
    void beginTurn() {
        cacheChoiceStats();
        Map<String, Integer> before = sessionStatsService.getCurrentStats(SESSION_ID);

        SessionStatLogsDTO applied = storyTurnTransactionService.beginTurn(SESSION_ID, 1);

        // 턴이 올라가고, 1번 선택지의 스탯 변화(지혜 +2)가 스탯 로그로 저장된다
        assertEquals(3, currentTurn());
        assertNotNull(applied);
        assertEquals(SESSION_ID, applied.getStorySessionId());
        assertEquals(3, applied.getTurn());
        assertEquals(2, applied.getWisdomDelta());
        assertEquals(before.get("wisdom") + 2, sessionStatsService.getCurrentStats(SESSION_ID).get("wisdom"));
    }

    @Test
    void beginTurn_withoutCache() {
        // 선택지 입력인데 캐시가 없으면 스탯 로그 없이 턴만 올라간다
        assertNull(storyTurnTransactionService.beginTurn(SESSION_ID, 1));
        assertEquals(3, currentTurn());
    }

    @Test
    void beginTurn_freeInput() {
        // 자유 입력(choiceNumber = null)은 이 시점에 스탯 로그를 만들지 않는다
        assertNull(storyTurnTransactionService.beginTurn(SESSION_ID, null));
        assertEquals(3, currentTurn());
    }

    @Test
    void beginTurn_notInProgress() {
        // 1번 세션은 완결(COMPLETED)이라 새 턴을 시작할 수 없다
        assertThrows(NoSuchElementException.class, () -> storyTurnTransactionService.beginTurn(1L, 1));
    }

    @Test
    void completeTurn() {
        cacheChoiceStats();
        SessionStatLogsDTO applied = storyTurnTransactionService.beginTurn(SESSION_ID, 1);
        LlmItemEvent loseDagger = LlmItemEvent.builder()
                .type(ItemEventType.LOSE)
                .itemName("핏빛 묻은 단검")
                .itemDescription("설명")
                .itemContext(ItemContext.MINOR)
                .build();

        TurnProcessResult result = storyTurnTransactionService.completeTurn(SESSION_ID, 1, applied, turnResult(loseDagger));

        assertEquals("스토리 본문", result.getStory());
        assertEquals(List.of("choice1", "choice2", "choice3"), result.getChoices());
        assertNull(result.getEndingType()); // 진행도 낮아서 엔딩 아님
        assertEquals(3, result.getSession().getCurrentTurn());
        assertEquals(applied.getId(), result.getAppliedStatLog().getId());
        // 아이템 LOSE 이벤트: 보유 중이던 단검이 사라진다
        assertEquals("핏빛 묻은 단검", result.getRemovedItemName());
        assertEquals(3L, result.getRemovedItemId());
        assertTrue(sessionItemsService.getInventory(SESSION_ID).stream()
                .map(SessionItemsDTO::getId).noneMatch(id -> id.equals(3L)));
        // 다음 턴용 선택지별 스탯 변화가 캐시에 저장된다
        assertNotNull(storyCacheService.getChoiceStats(SESSION_ID));
        // 서버가 5개 스탯을 모두 채워서 저장한다
        assertEquals(Map.of("wisdom", 1, "strength", 0, "agility", 0, "charisma", 0, "luck", 0),
                storyCacheService.getChoiceStats(SESSION_ID).get("choice1"));
    }

    @Test
    void completeTurn_nullAction() {
        // 스토리와 무관한 입력: 선택지도 스탯 변화도 없으면 턴을 되돌린다
        LlmTurnResult nullAction = LlmTurnResult.builder()
                .story("스토리와 관련 없는 질문입니다.")
                .choices(List.of())
                .statChanges(Map.of())
                .endingFlag(false)
                .hiddenEventFlag(false)
                .build();
        storyTurnTransactionService.beginTurn(SESSION_ID, null);
        assertEquals(3, currentTurn());

        TurnProcessResult result = storyTurnTransactionService.completeTurn(SESSION_ID, null, null, nullAction);

        assertEquals(2, currentTurn());
        assertTrue(result.getChoices().isEmpty());
        assertEquals("스토리와 관련 없는 질문입니다.", result.getStory());
    }

    @Test
    void compensateTurn() {
        cacheChoiceStats();
        Map<String, Integer> before = sessionStatsService.getCurrentStats(SESSION_ID);
        SessionStatLogsDTO applied = storyTurnTransactionService.beginTurn(SESSION_ID, 1);
        assertEquals(3, currentTurn());

        storyTurnTransactionService.compensateTurn(SESSION_ID, applied);

        // 올라갔던 턴과 저장했던 스탯 로그가 원래대로 돌아온다
        assertEquals(2, currentTurn());
        assertEquals(before, sessionStatsService.getCurrentStats(SESSION_ID));
    }
}
