package com.worldtaletalk.inventory.service;

import com.worldtaletalk.inventory.dto.SessionItemsDTO;
import com.worldtaletalk.item.domain.ItemGrade;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@Slf4j
@Transactional
@SpringBootTest
class SessionItemsServiceImplTest {
    @Autowired private SessionItemsService sessionItemsService;
    @PersistenceContext private EntityManager em;

    // 롤백되는 테스트라도 DB 반영 여부를 확인하려면 1차 캐시를 비우고 다시 조회해야 한다
    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    @Test
    void addItem() {
        SessionItemsDTO added = sessionItemsService.addItem(2L, 7, "검", "칼임 그냥 테스트용", ItemGrade.COMMON);
        flushAndClear();

        List<SessionItemsDTO> inventory = sessionItemsService.getInventory(2L);
        SessionItemsDTO saved = inventory.stream()
                .filter(item -> item.getId().equals(added.getId())).findFirst().orElseThrow();

        assertEquals("검", saved.getItemName());
        assertEquals("칼임 그냥 테스트용", saved.getItemDescription());
        assertEquals(ItemGrade.COMMON, saved.getGrade());
        assertEquals(7, saved.getGainedAtTurn());
        assertTrue(saved.isActive());
        // COMMON 설정(더미): 단일 스탯 0~1, 합 최대 2
        int[] bonuses = {saved.getWisdomBonus(), saved.getStrengthBonus(), saved.getAgilityBonus(),
                saved.getCharismaBonus(), saved.getLuckBonus()};
        for (int bonus : bonuses) {
            assertTrue(bonus >= 0 && bonus <= 1, "단일 보정치 범위 초과 : " + bonus);
        }
        assertTrue(java.util.Arrays.stream(bonuses).sum() <= 2, "보정치 합 초과");
        assertEquals(2, inventory.size()); // 더미 1개 + 추가 1개
    }

    @Test
    void dropItem() {
        // 더미: 2번 세션의 3번 아이템(핏빛 묻은 단검)은 보유 중
        assertTrue(sessionItemsService.getInventory(2L).stream().anyMatch(item -> item.getId().equals(3L)));

        sessionItemsService.dropItem(2L, 3L);
        flushAndClear();

        // 버린 아이템은 보유 목록에서 빠진다
        assertTrue(sessionItemsService.getInventory(2L).stream().noneMatch(item -> item.getId().equals(3L)));
    }

    @Test
    void dropItem_otherSession() {
        // 3번 아이템은 2번 세션 소유라서 1번 세션에서는 버릴 수 없다
        assertThrows(IllegalArgumentException.class, () -> sessionItemsService.dropItem(1L, 3L));
    }

    @Test
    void getInventory() {
        List<SessionItemsDTO> inventory = sessionItemsService.getInventory(2L);

        assertEquals(1, inventory.size());
        SessionItemsDTO item = inventory.get(0);
        assertEquals("핏빛 묻은 단검", item.getItemName());
        assertEquals(ItemGrade.CURSED, item.getGrade());
        assertEquals(2, item.getStrengthBonus());
        assertEquals(-1, item.getLuckBonus());
        assertTrue(item.isActive());
    }

    @Test
    void getInventory_dropped() {
        // 3번 세션의 아이템은 이미 버려진 상태(is_active=false)라 목록에 없다
        assertTrue(sessionItemsService.getInventory(3L).isEmpty());
    }
}
