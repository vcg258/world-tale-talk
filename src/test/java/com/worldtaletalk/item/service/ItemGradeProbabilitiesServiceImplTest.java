package com.worldtaletalk.item.service;

import com.worldtaletalk.item.domain.ItemGrade;
import com.worldtaletalk.item.domain.itemgradeprobabilities.PhaseType;
import com.worldtaletalk.item.dto.ItemGradeProbabilitiesDTO;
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
class ItemGradeProbabilitiesServiceImplTest {
    @Autowired private ItemGradeProbabilitiesService itemGradeProbabilitiesService;

    @Test
    void getProbabilities() {
        List<ItemGradeProbabilitiesDTO> all = itemGradeProbabilitiesService.getProbabilities();

        // 3구간 x 4등급
        assertEquals(12, all.size());
        // 구간별 확률 합은 100
        for (PhaseType phase : PhaseType.values()) {
            int sum = all.stream().filter(p -> p.getPhase() == phase).mapToInt(ItemGradeProbabilitiesDTO::getProbability).sum();
            assertEquals(100, sum, phase + " 구간 확률 합");
        }
    }

    @Test
    void getProbabilitiesByPhase() {
        List<ItemGradeProbabilitiesDTO> early = itemGradeProbabilitiesService.getProbabilitiesByPhase(PhaseType.EARLY);

        assertEquals(4, early.size());
        assertTrue(early.stream().allMatch(p -> p.getPhase() == PhaseType.EARLY));
        assertEquals(55, early.stream().filter(p -> p.getGrade() == ItemGrade.COMMON).findFirst().orElseThrow().getProbability());
        assertEquals(5, early.stream().filter(p -> p.getGrade() == ItemGrade.CURSED).findFirst().orElseThrow().getProbability());
    }
}
