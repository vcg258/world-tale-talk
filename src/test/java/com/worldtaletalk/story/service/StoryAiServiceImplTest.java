package com.worldtaletalk.story.service;

import com.worldtaletalk.global.support.SessionDataSnapshot;
import com.worldtaletalk.story.cache.StoryCacheService;
import com.worldtaletalk.story.dto.LlmTurnResult;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * LLM(OpenAI)을 실제로 호출하므로 응답 내용은 매번 달라진다. 응답이 비어 있지 않은지 같은 구조만 검증한다.
 * 스트리밍은 채팅 메모리를 다른 스레드에서 바로 커밋하기 때문에 롤백이 통하지 않는다.
 * 그런 테스트는 트랜잭션 밖(NOT_SUPPORTED)에서 실행하고 SessionDataSnapshot 으로 원래 상태로 되돌린다.
 */
@Slf4j
@Transactional
@SpringBootTest
class StoryAiServiceImplTest {
    @Autowired private StoryAiService storyAiService;
    @Autowired private VectorStore vectorStore;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private StoryCacheService storyCacheService;

    // 세계관 설정 청크 조회 (같은 메타데이터 필터로 삭제도 한다)
    private List<Document> worldChunks(Long worldId) {
        FilterExpressionBuilder b = new FilterExpressionBuilder();
        Filter.Expression filter = b.and(
                b.eq("sourceType", "WORLD_SETTING"),
                b.eq("sourceId", worldId.toString())
        ).build();
        return vectorStore.similaritySearch(SearchRequest.builder()
                .query("world setting").topK(10000).similarityThreshold(0.0).filterExpression(filter).build());
    }

    @Test
    void indexWorld() {
        storyAiService.indexWorld(1L);

        List<Document> chunks = worldChunks(1L);
        assertFalse(chunks.isEmpty());
        assertTrue(chunks.stream().allMatch(d -> "1".equals(d.getMetadata().get("sourceId"))));
        assertTrue(chunks.stream().allMatch(d -> "WORLD_SETTING".equals(d.getMetadata().get("sourceType"))));

        // 다시 인덱싱해도 기존 청크를 지우고 등록하므로 개수가 늘어나지 않는다
        storyAiService.indexWorld(1L);
        assertEquals(chunks.size(), worldChunks(1L).size());
    }

    @Test
    void indexWorld_notFound() {
        assertThrows(NoSuchElementException.class, () -> storyAiService.indexWorld(999L));
    }

    @Test
    void deleteWorldIndex() {
        storyAiService.indexWorld(1L);
        assertFalse(worldChunks(1L).isEmpty());

        storyAiService.deleteWorldIndex(1L);

        assertTrue(worldChunks(1L).isEmpty());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void streamNarrative() {
        SessionDataSnapshot snapshot = SessionDataSnapshot.take(jdbc, storyCacheService);
        try {
            String narrative = storyAiService.streamNarrative(2L, "반갑다")
                    .collect(Collectors.joining())
                    .block();

            assertNotNull(narrative);
            assertFalse(narrative.isBlank());
        } finally {
            snapshot.restore();
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void generateMetadata() {
        SessionDataSnapshot snapshot = SessionDataSnapshot.take(jdbc, storyCacheService);
        try {
            String narrative = storyAiService.streamNarrative(2L, "반갑다")
                    .collect(Collectors.joining())
                    .block();

            LlmTurnResult result = storyAiService.generateMetadata(2L, "반갑다", narrative);

            assertNotNull(result);
        } finally {
            snapshot.restore();
        }
    }

    @Test
    void generateMetadata_sessionNotFound() {
        assertThrows(NoSuchElementException.class, () -> storyAiService.generateMetadata(999L, "반갑다", "서사"));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void streamEpilogue() {
        SessionDataSnapshot snapshot = SessionDataSnapshot.take(jdbc, storyCacheService);
        try {
            String result = storyAiService.streamEpilogue(1L, "하이")
                    .collect(Collectors.joining())
                    .block();

            assertNotNull(result);
            assertFalse(result.isBlank());
        } finally {
            snapshot.restore();
        }
    }

    @Test
    void modifyMainSummary() {
        String summary = storyAiService.modifyMainSummary(1L);

        assertNotNull(summary);
        assertFalse(summary.isBlank());
    }
}
