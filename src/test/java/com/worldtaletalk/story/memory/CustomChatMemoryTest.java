package com.worldtaletalk.story.memory;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

@Slf4j
@Transactional
@SpringBootTest
class CustomChatMemoryTest {
    @Autowired private CustomChatMemory customChatMemory;
    @PersistenceContext private EntityManager em;

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    @Test
    void add() {
        List<Message> messages = List.of(
                new AssistantMessage("하이"),
                new UserMessage("바이")
        );

        customChatMemory.add("1", messages);
        flushAndClear();

        // 최근 10건 조회에 방금 저장한 두 메시지가 들어 있다 (더미 1번 세션은 메인 스토리 20건이라 10건으로 잘린다)
        List<Message> saved = customChatMemory.get("1");
        assertEquals(10, saved.size());
        List<Message> last2 = saved.subList(saved.size() - 2, saved.size());
        assertEquals(Set.of("하이", "바이"), last2.stream().map(Message::getText).collect(Collectors.toSet()));
        assertTrue(last2.stream().anyMatch(m -> m instanceof AssistantMessage && "하이".equals(m.getText())));
        assertTrue(last2.stream().anyMatch(m -> m instanceof UserMessage && "바이".equals(m.getText())));
    }

    @Test
    void add_sessionNotFound() {
        assertThrows(NoSuchElementException.class, () -> customChatMemory.add("999", List.of(new UserMessage("하이"))));
    }

    @Test
    void get() {
        List<Message> messages = customChatMemory.get("1");

        // 더미 1번 세션(COMPLETED): 메인 스토리 마지막 10건을 시간 오름차순으로 반환한다 (에필로그 제외)
        assertEquals(10, messages.size());
        assertEquals("해냈어. 이제 마법이 돌아올 거야.", messages.get(messages.size() - 1).getText());
        assertInstanceOf(UserMessage.class, messages.get(messages.size() - 1));
        assertTrue(messages.stream().noneMatch(m -> "다행이야. 책을 지켜낸 보람이 있었네.".equals(m.getText())), "에필로그 메시지가 섞임");
    }

    @Test
    void clear() {
        assertFalse(customChatMemory.get("1").isEmpty());

        customChatMemory.clear("1");
        flushAndClear();

        assertTrue(customChatMemory.get("1").isEmpty());
        assertFalse(customChatMemory.get("2").isEmpty()); // 다른 세션 메시지는 그대로
    }
}
