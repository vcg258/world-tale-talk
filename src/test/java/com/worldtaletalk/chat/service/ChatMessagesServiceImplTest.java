package com.worldtaletalk.chat.service;

import com.worldtaletalk.chat.dto.ChatMessagesDTO;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@Slf4j
@Transactional
@SpringBootTest
class ChatMessagesServiceImplTest {
    @Autowired private ChatMessagesService chatMessagesService;

    @Test
    void getChatMessages() {
        List<ChatMessagesDTO> result = chatMessagesService.getChatMessages(1L, null);

        // 더미: 1번 세션은 24건이지만 한 번에 최대 20건, 최신순
        assertEquals(20, result.size());
        assertTrue(result.stream().allMatch(m -> m.getStorySessionId().equals(1L)));
        for (int i = 1; i < result.size(); i++) {
            assertFalse(result.get(i).getCreatedAt().isAfter(result.get(i - 1).getCreatedAt()), "최신순이 아님");
        }
    }

    @Test
    void getChatMessages_cursor() {
        List<ChatMessagesDTO> first = chatMessagesService.getChatMessages(1L, null);
        LocalDateTime cursor = first.get(first.size() - 1).getCreatedAt();

        List<ChatMessagesDTO> next = chatMessagesService.getChatMessages(1L, cursor);

        // 커서(가장 오래된 메시지 시각)보다 이전 메시지만 이어서 조회
        assertFalse(next.isEmpty());
        assertTrue(next.stream().allMatch(m -> m.getCreatedAt().isBefore(cursor)));
    }
}
