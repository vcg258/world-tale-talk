package com.worldtaletalk.world.service;

import com.worldtaletalk.world.domain.WorldGenre;
import com.worldtaletalk.world.dto.WorldsDTO;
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

/**
 * 더미: 1 엘프헤임의 몰락(플레이 4), 2 강호행 각성록(3), 3 네온 오르비스(1), 4 안개 저택의 초대장(비활성)
 * addWorld / modifyWorld 는 벡터 인덱싱 때문에 임베딩 API 를 호출한다.
 */
@Slf4j
@Transactional
@SpringBootTest
class WorldsServiceImplTest {
    @Autowired private WorldsService worldsService;
    @PersistenceContext private EntityManager em;

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    @Test
    void getAllWorlds() {
        assertEquals(4, worldsService.getAllWorlds().size());
    }

    @Test
    void getWorldById() {
        WorldsDTO world = worldsService.getWorldById(1L);

        assertEquals("엘프헤임의 몰락", world.getName());
        assertEquals(WorldGenre.FANTASY, world.getGenre());
        assertEquals(10, world.getTargetTurn());
        assertTrue(world.getActive());
    }

    @Test
    void getWorldById_notFound() {
        assertThrows(NoSuchElementException.class, () -> worldsService.getWorldById(999L));
    }

    @Test
    void getWorldByActiveId_inactive() {
        // 4번 세계관은 비활성이라 활성 조회로는 찾을 수 없다
        assertThrows(NoSuchElementException.class, () -> worldsService.getWorldByActiveId(4L));
        assertEquals(1L, worldsService.getWorldByActiveId(1L).getId());
    }

    @Test
    void getActiveWorlds() {
        List<WorldsDTO> worlds = worldsService.getActiveWorlds();

        assertEquals(3, worlds.size());
        assertTrue(worlds.stream().allMatch(WorldsDTO::getActive));
    }

    @Test
    void getFeaturedWorlds() {
        // 플레이 수 많은 순, 활성 세계관만
        List<WorldsDTO> featured = worldsService.getFeaturedWorlds(5);

        assertEquals(List.of(1L, 2L, 3L), featured.stream().map(WorldsDTO::getId).toList());
        assertEquals(List.of(1L, 2L), worldsService.getFeaturedWorlds(2).stream().map(WorldsDTO::getId).toList());
    }

    @Test
    void addWorld() {
        WorldsDTO worldsDTO = WorldsDTO.builder()
                .name("test")
                .genre(WorldGenre.SF)
                .description("test")
                .settingText("test")
                .targetTurn(30)
                .active(true)
                .build();

        worldsService.addWorld(worldsDTO);
        flushAndClear();

        List<WorldsDTO> worlds = worldsService.getAllWorlds();
        assertEquals(5, worlds.size());
        WorldsDTO saved = worlds.stream().filter(w -> "test".equals(w.getName())).findFirst().orElseThrow();
        assertEquals(WorldGenre.SF, saved.getGenre());
        assertEquals("test", saved.getDescription());
        assertEquals("test", saved.getSettingText());
        assertEquals(30, saved.getTargetTurn());
        assertTrue(saved.getActive());
    }

    @Test
    void addWorld_invalidTargetTurn() {
        WorldsDTO worldsDTO = WorldsDTO.builder()
                .name("test").genre(WorldGenre.SF).description("test").settingText("test").targetTurn(9).active(true).build();

        assertThrows(IllegalArgumentException.class, () -> worldsService.addWorld(worldsDTO));
    }

    @Test
    void modifyWorld() {
        WorldsDTO worldsDTO = WorldsDTO.builder()
                .id(3L)
//                .name("test")
//                .genre(WorldGenre.SF)
//                .description("test")
//                .settingText("test")
                .targetTurn(30)
                .active(false)
                .build();

        worldsService.modifyWorld(worldsDTO);
        flushAndClear();

        WorldsDTO modified = worldsService.getWorldById(3L);
        assertEquals(30, modified.getTargetTurn());
        assertFalse(modified.getActive());
        assertEquals("네온 오르비스", modified.getName()); // 보내지 않은 항목은 기존 값 유지
        assertEquals(WorldGenre.SF, modified.getGenre());
        assertEquals(2, worldsService.getActiveWorlds().size());
    }
}
