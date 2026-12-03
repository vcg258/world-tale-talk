package com.worldtaletalk.persona.service;

import com.worldtaletalk.persona.dto.PersonasBaseStatsDTO;
import com.worldtaletalk.persona.dto.PersonasDTO;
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
class PersonasBaseStatsServiceImplTest {
    @Autowired PersonasBaseStatsService personasBaseStatsService;
    @Autowired PersonasService personasService;
    @PersistenceContext private EntityManager em;

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    @Test
    void getPersonasBaseStatsList() {
        List<PersonasBaseStatsDTO> list = personasBaseStatsService.getPersonasBaseStatsList();

        assertEquals(7, list.size()); // 더미 페르소나 7명
    }

    @Test
    void getPersonasBaseStats() {
        PersonasBaseStatsDTO stats = personasBaseStatsService.getPersonasBaseStats(1L);

        assertEquals(1L, stats.getId());
        assertEquals(1L, stats.getPersonaId());
        assertEquals(9, stats.getWisdom());
    }

    @Test
    void getPersonasBaseStats_notFound() {
        assertThrows(NoSuchElementException.class, () -> personasBaseStatsService.getPersonasBaseStats(999L));
    }

    @Test
    void getPersonasBaseStatsByPersonaId() {
        // 더미: 1번 페르소나(아일린) 9, 3, 5, 6, 4
        PersonasBaseStatsDTO stats = personasBaseStatsService.getPersonasBaseStatsByPersonaId(1L);

        assertEquals(1L, stats.getPersonaId());
        assertEquals(9, stats.getWisdom());
        assertEquals(3, stats.getStrength());
        assertEquals(5, stats.getAgility());
        assertEquals(6, stats.getCharisma());
        assertEquals(4, stats.getLuck());
    }

    @Test
    void addPersonaBaseStats() {
        // 더미 페르소나는 이미 기본 스탯이 있으므로(unique) 스탯이 없는 새 페르소나를 만들어서 추가한다
        Long newPersonaId = personasService.addPersona(PersonasDTO.builder()
                .worldId(1L).name("name").description("description").background("background").active(true).build());
        PersonasBaseStatsDTO baseStatsDTO = PersonasBaseStatsDTO.builder()
                .personaId(newPersonaId)
                .wisdom(8)
                .strength(8)
                .agility(8)
                .charisma(8)
                .luck(8)
                .build();

        personasBaseStatsService.addPersonaBaseStats(baseStatsDTO);
        flushAndClear();

        PersonasBaseStatsDTO saved = personasBaseStatsService.getPersonasBaseStatsByPersonaId(newPersonaId);
        assertEquals(newPersonaId, saved.getPersonaId());
        assertEquals(List.of(8, 8, 8, 8, 8),
                List.of(saved.getWisdom(), saved.getStrength(), saved.getAgility(), saved.getCharisma(), saved.getLuck()));
        assertEquals(8, personasBaseStatsService.getPersonasBaseStatsList().size());
    }

    @Test
    void modifyPersonaBaseStats() {
        PersonasBaseStatsDTO baseStatsDTO = PersonasBaseStatsDTO.builder()
                .id(7L)
                .wisdom(10)
                .strength(10)
                .agility(10)
                .charisma(10)
                .luck(10)
                .build();

        personasBaseStatsService.modifyPersonaBaseStats(baseStatsDTO);
        flushAndClear();

        PersonasBaseStatsDTO modified = personasBaseStatsService.getPersonasBaseStats(7L);
        assertEquals(7L, modified.getPersonaId()); // 스탯 PK 7번은 7번 페르소나 소유 (더미 9, 2, 5, 8, 4 였음)
        assertEquals(List.of(10, 10, 10, 10, 10),
                List.of(modified.getWisdom(), modified.getStrength(), modified.getAgility(), modified.getCharisma(), modified.getLuck()));
    }

    @Test
    void modifyPersonaBaseStats_nullKeepsOriginal() {
        // 지혜만 수정하고 나머지는 null -> 기존 값 유지 (더미 7번: 9, 2, 5, 8, 4)
        personasBaseStatsService.modifyPersonaBaseStats(PersonasBaseStatsDTO.builder().id(7L).wisdom(1).build());
        flushAndClear();

        PersonasBaseStatsDTO modified = personasBaseStatsService.getPersonasBaseStats(7L);
        assertEquals(List.of(1, 2, 5, 8, 4),
                List.of(modified.getWisdom(), modified.getStrength(), modified.getAgility(), modified.getCharisma(), modified.getLuck()));
    }
}
