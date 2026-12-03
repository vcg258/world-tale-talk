package com.worldtaletalk.item.service;

import com.worldtaletalk.item.domain.ItemGrade;
import com.worldtaletalk.item.dto.ItemGradeConfigsDTO;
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
class ItemGradeConfigsServiceImplTest {
    @Autowired private ItemGradeConfigsService itemGradeConfigsService;
    @PersistenceContext private EntityManager em;

    @Test
    void getGradeConfigs() {
        List<ItemGradeConfigsDTO> configs = itemGradeConfigsService.getGradeConfigs();

        // 더미: COMMON, RARE, EPIC, CURSED
        assertEquals(4, configs.size());
        assertEquals(List.of(ItemGrade.COMMON, ItemGrade.RARE, ItemGrade.EPIC, ItemGrade.CURSED),
                configs.stream().map(ItemGradeConfigsDTO::getGrade).sorted().toList());
    }

    @Test
    void getGradeConfig() {
        ItemGradeConfigsDTO common = itemGradeConfigsService.getGradeConfig(1L);

        assertEquals(ItemGrade.COMMON, common.getGrade());
        assertEquals(2, common.getStatSumMax());
        assertEquals(1, common.getSingleMax());
        assertEquals(0, common.getSingleMin());
        assertFalse(common.getCanNegative());
    }

    @Test
    void getGradeConfig_notFound() {
        assertThrows(NoSuchElementException.class, () -> itemGradeConfigsService.getGradeConfig(999L));
    }

    @Test
    void modifyGradeConfig() {
        // COMMON(id=1): statSumMax=2->3, singleMax=1->2, singleMin=0->1, canNegative=false 로 수정
        ItemGradeConfigsDTO dto = ItemGradeConfigsDTO.builder()
                .statSumMax(3)
                .singleMax(2)
                .singleMin(1)
                .canNegative(false)
                .build();

        itemGradeConfigsService.modifyGradeConfig(1L, dto);
        em.flush();
        em.clear();

        ItemGradeConfigsDTO modified = itemGradeConfigsService.getGradeConfig(1L);
        assertEquals(ItemGrade.COMMON, modified.getGrade()); // 등급은 그대로
        assertEquals(3, modified.getStatSumMax());
        assertEquals(2, modified.getSingleMax());
        assertEquals(1, modified.getSingleMin());
        assertFalse(modified.getCanNegative());
    }

    @Test
    void modifyGradeConfig_nullKeepsOriginal() {
        // null 로 보낸 항목은 기존 값을 유지한다
        itemGradeConfigsService.modifyGradeConfig(1L, ItemGradeConfigsDTO.builder().statSumMax(5).build());
        em.flush();
        em.clear();

        ItemGradeConfigsDTO modified = itemGradeConfigsService.getGradeConfig(1L);
        assertEquals(5, modified.getStatSumMax());
        assertEquals(1, modified.getSingleMax());
        assertEquals(0, modified.getSingleMin());
    }
}
