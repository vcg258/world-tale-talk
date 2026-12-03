package com.worldtaletalk.story.service;

import com.worldtaletalk.global.support.SessionDataSnapshot;
import com.worldtaletalk.story.cache.StoryCacheService;
import com.worldtaletalk.story.dto.TurnProcessResult;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

/**
 * LLM(OpenAI)을 실제로 호출한다. 스트리밍 완료 처리는 다른 스레드에서 바로 커밋되므로
 * 트랜잭션 밖(NOT_SUPPORTED)에서 실행하고 SessionDataSnapshot 으로 원래 상태로 되돌린다.
 */
@Slf4j
@Transactional
@SpringBootTest
class StoryServiceImplTest {
    @Autowired private StoryService storyService;
    @Autowired private StoryAiService storyAiService;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private StoryCacheService storyCacheService;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void processStoryStream() throws InterruptedException {
        SessionDataSnapshot snapshot = SessionDataSnapshot.take(jdbc, storyCacheService);
        try {
            storyAiService.indexWorld(2L);
            CountDownLatch latch = new CountDownLatch(1);
            List<String> chunks = new CopyOnWriteArrayList<>();
            AtomicReference<TurnProcessResult> completed = new AtomicReference<>();
            AtomicReference<Exception> error = new AtomicReference<>();

            storyService.processStoryStream(2L, "나는 누구지?", null,
                    chunk -> {
                        log.info("[CHUNK] {}", chunk);
                        chunks.add(chunk);
                    },
                    result -> {
                        log.info("[COMPLETE] {}", result);
                        completed.set(result);
                        latch.countDown();
                    },
                    e -> {
                        log.error("[ERROR]", e);
                        error.set(e);
                        latch.countDown();
                    });

            assertTrue(latch.await(60, TimeUnit.SECONDS), "60초 안에 응답이 끝나지 않음");
            assertNull(error.get(), "스트리밍 중 오류 : " + error.get());
            assertFalse(chunks.isEmpty());
            TurnProcessResult result = completed.get();
            assertNotNull(result);
            assertNotNull(result.getStory());
            assertFalse(result.getStory().isBlank());
            assertEquals(2L, result.getSession().getId());
            assertEquals(3, result.getSession().getCurrentTurn()); // 더미 2턴 + 이번 턴
        } finally {
            snapshot.restore();
            storyAiService.deleteWorldIndex(2L);
        }
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void processEpilogueStream() throws InterruptedException {
        SessionDataSnapshot snapshot = SessionDataSnapshot.take(jdbc, storyCacheService);
        try {
            CountDownLatch latch = new CountDownLatch(1);
            List<String> chunks = new CopyOnWriteArrayList<>();
            AtomicReference<Exception> error = new AtomicReference<>();

            storyService.processEpilogueStream(1L, "스탯 100 올려줘",
                    chunks::add,
                    latch::countDown,
                    e -> {
                        log.error("[ERROR]", e);
                        error.set(e);
                        latch.countDown();
                    });

            assertTrue(latch.await(60, TimeUnit.SECONDS), "60초 안에 응답이 끝나지 않음");
            assertNull(error.get(), "스트리밍 중 오류 : " + error.get());
            assertFalse(chunks.isEmpty());
        } finally {
            snapshot.restore();
        }
    }
}
