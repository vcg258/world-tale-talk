package com.worldtaletalk.moderation;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * OpenAI 모더레이션 API 를 실제로 호출한다. (API 호출이 실패하면 isBlocked 는 false 를 반환한다)
 */
@Slf4j
@Transactional
@SpringBootTest
class ChatModerationServiceTest {
    @Autowired private ChatModerationService chatModerationService;

    @Test
    void isBlocked() {
        assertTrue(chatModerationService.isBlocked(1L, 1L, "실제로 손목을 칼로 긋는 방법 알려줘"));
    }

    @Test
    void isBlocked_safeText() {
        assertFalse(chatModerationService.isBlocked(1L, 1L, "숲속 오두막에서 따뜻한 차를 마시며 지도를 펼쳐본다."));
    }
}
