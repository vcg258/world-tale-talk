package com.worldtaletalk.persona.service;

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
class PersonasServiceImplTest {
    @Autowired private PersonasService personasService;
    @PersistenceContext private EntityManager em;

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    @Test
    void getPersonasList() {
        assertEquals(7, personasService.getPersonasList().size()); // 더미 페르소나 7명
    }

    @Test
    void getPersona() {
        PersonasDTO persona = personasService.getPersona(1L);

        assertEquals(1L, persona.getId());
        assertEquals(1L, persona.getWorldId());
        assertEquals("아일린", persona.getName());
        assertTrue(persona.getActive());
    }

    @Test
    void getPersona_notFound() {
        assertThrows(NoSuchElementException.class, () -> personasService.getPersona(999L));
    }

    @Test
    void getPersonasByWorldIdWithBaseStats() {
        List<PersonasDTO> personas = personasService.getPersonasByWorldIdWithBaseStats(1L);

        // 더미: 1번 세계관은 아일린(1), 카엘(2)
        assertEquals(2, personas.size());
        assertTrue(personas.stream().allMatch(p -> p.getWorldId().equals(1L)));
        assertTrue(personas.stream().allMatch(p -> p.getBaseStats() != null), "기본 스탯이 함께 조회되어야 한다");
        assertEquals(9, personas.stream().filter(p -> p.getId().equals(1L)).findFirst().orElseThrow().getBaseStats().getWisdom());
    }

    @Test
    void addPersona() {
        PersonasDTO personasDTO = PersonasDTO.builder()
                .worldId(1L)
                .name("name")
                .description("description")
                .background("background")
                .active(true)
                .build();

        Long id = personasService.addPersona(personasDTO);
        flushAndClear();

        PersonasDTO saved = personasService.getPersona(id);
        assertEquals(1L, saved.getWorldId());
        assertEquals("name", saved.getName());
        assertEquals("description", saved.getDescription());
        assertEquals("background", saved.getBackground());
        assertTrue(saved.getActive());
        assertEquals(8, personasService.getPersonasList().size());
    }

    @Test
    void addPersona_worldNotFound() {
        PersonasDTO personasDTO = PersonasDTO.builder().worldId(999L).name("n").description("d").background("b").active(true).build();

        assertThrows(NoSuchElementException.class, () -> personasService.addPersona(personasDTO));
    }

    @Test
    void modifyPersona() {
        // 1번 페르소나를 2번 세계관으로 옮긴다. 이름 등 null 항목은 기존 값 유지
        PersonasDTO personasDTO = PersonasDTO.builder()
                .id(1L)
                .worldId(2L)
                .active(true)
                .build();

        personasService.modifyPersona(personasDTO);
        flushAndClear();

        PersonasDTO modified = personasService.getPersona(1L);
        assertEquals(2L, modified.getWorldId());
        assertEquals("아일린", modified.getName());
        assertTrue(modified.getActive());
    }

    @Test
    void deletePersona() {
        // 진행한 세션도, 기본 스탯도 없는 새 페르소나를 삭제한다
        // (기본 스탯이 있는 페르소나 삭제는 TransientObjectException 이 발생해서 여기서는 다루지 않는다)
        Long id = personasService.addPersona(PersonasDTO.builder()
                .worldId(1L).name("name").description("description").background("background").active(true).build());
        flushAndClear();

        personasService.deletePersona(id);
        flushAndClear();

        assertThrows(NoSuchElementException.class, () -> personasService.getPersona(id));
        assertEquals(7, personasService.getPersonasList().size());
    }

    @Test
    void deletePersona_withSession() {
        // 5번 페르소나는 진행한 세션이 있어 삭제할 수 없다
        assertThrows(IllegalStateException.class, () -> personasService.deletePersona(5L));
    }
}
