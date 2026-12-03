package com.worldtaletalk.rating.service;

import com.worldtaletalk.rating.dto.WorldRatingsDTO;
import com.worldtaletalk.session.domain.SessionStatus;
import com.worldtaletalk.session.service.StorySessionsService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.transaction.annotation.Transactional;

import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;

@Slf4j
@Transactional
@SpringBootTest
class WorldRatingsServiceImplTest {
    @Autowired private WorldRatingsService worldRatingsService;
    @Autowired private StorySessionsService storySessionsService;
    @PersistenceContext private EntityManager em;

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    @Test
    void getWorldRatings() {
        // 더미: 1번 세계관 별점은 김판타지(user1)가 남긴 2건
        Page<WorldRatingsDTO> all = worldRatingsService.getWorldRatings(1L, null, 1);

        assertEquals(2, all.getTotalElements());
        assertTrue(all.getContent().stream().allMatch(r -> r.getWorldId().equals(1L)));
        assertTrue(all.getContent().stream().allMatch(r -> "김판타지".equals(r.getUserNickname())));
    }

    @Test
    void getWorldRatings_nicknameFilter() {
        assertEquals(2, worldRatingsService.getWorldRatings(1L, "김판타지", 1).getTotalElements());
        assertEquals(0, worldRatingsService.getWorldRatings(1L, "관리자", 1).getTotalElements());
    }

    @Test
    void addWorldRating() {
        // 완결된 세션 중 평점이 없는 세션이 더미에 없으므로 포기(ABANDONED) 세션을 완결 처리한 뒤 등록한다
        storySessionsService.modifyStorySessionByStatus(3L, SessionStatus.COMPLETED);
        WorldRatingsDTO worldRatingsDTO = WorldRatingsDTO.builder()
                .userId(3L)
                .worldId(1L)
                .storySessionId(3L)
                .score((short) 3)
                .review("test")
                .build();

        worldRatingsService.addWorldRating(worldRatingsDTO);
        flushAndClear();

        Page<WorldRatingsDTO> mine = worldRatingsService.getMyRatings(3L, 1);
        assertEquals(4, mine.getTotalElements()); // 더미 3건 + 추가 1건
        WorldRatingsDTO saved = mine.getContent().stream()
                .filter(r -> r.getStorySessionId().equals(3L)).findFirst().orElseThrow();
        assertEquals((short) 3, saved.getScore());
        assertEquals("test", saved.getReview());
        assertEquals(1L, saved.getWorldId());
        assertEquals(3L, saved.getUserId());
    }

    @Test
    void addWorldRating_notCompleted() {
        // 진행 중(IN_PROGRESS)인 2번 세션은 평점을 등록할 수 없다
        WorldRatingsDTO worldRatingsDTO = WorldRatingsDTO.builder()
                .userId(4L).worldId(2L).storySessionId(2L).score((short) 3).review("test").build();

        assertThrows(IllegalStateException.class, () -> worldRatingsService.addWorldRating(worldRatingsDTO));
    }

    @Test
    void addWorldRating_duplicate() {
        // 1번 세션은 이미 평점이 있다
        WorldRatingsDTO worldRatingsDTO = WorldRatingsDTO.builder()
                .userId(3L).worldId(1L).storySessionId(1L).score((short) 3).review("test").build();

        assertThrows(IllegalStateException.class, () -> worldRatingsService.addWorldRating(worldRatingsDTO));
    }

    @Test
    void modifyWorldRating() {
        WorldRatingsDTO worldRatingsDTO = WorldRatingsDTO.builder()
                .id(3L)
                .userId(3L)
                .worldId(1L)
                .storySessionId(1L)
//                .score((short) 3)
                .review("test1")
                .build();

        worldRatingsService.modifyWorldRating(worldRatingsDTO);
        flushAndClear();

        WorldRatingsDTO modified = worldRatingsService.getMyRatingByRatingId(3L);
        assertEquals("test1", modified.getReview());
        assertEquals((short) 4, modified.getScore()); // score 를 보내지 않았으므로 기존 값 유지
    }

    @Test
    void modifyWorldRating_otherUser() {
        // 3번 별점은 3번 유저가 작성한 것이라 1번 유저는 수정할 수 없다
        WorldRatingsDTO worldRatingsDTO = WorldRatingsDTO.builder()
                .id(3L).userId(1L).worldId(1L).storySessionId(1L).review("test1").build();

        assertThrows(IllegalArgumentException.class, () -> worldRatingsService.modifyWorldRating(worldRatingsDTO));
    }

    @Test
    void deleteWorldRating() {
        worldRatingsService.deleteWorldRating(5L);
        flushAndClear();

        assertThrows(NoSuchElementException.class, () -> worldRatingsService.getMyRatingByRatingId(5L));
        assertEquals(2, worldRatingsService.getMyRatings(3L, 1).getTotalElements());
    }

    @Test
    void getMyRatingByRatingId() {
        WorldRatingsDTO rating = worldRatingsService.getMyRatingByRatingId(1L);

        assertEquals(1L, rating.getId());
        assertEquals(3L, rating.getUserId());
        assertEquals(1L, rating.getWorldId());
        assertEquals(1L, rating.getStorySessionId());
        assertEquals((short) 5, rating.getScore());
    }

    @Test
    void getMyRatings() {
        Page<WorldRatingsDTO> ratings = worldRatingsService.getMyRatings(3L, 1);

        assertEquals(3, ratings.getTotalElements()); // 더미: 3번 유저가 남긴 별점 3건
        assertTrue(ratings.getContent().stream().allMatch(r -> r.getUserId().equals(3L)));
    }

    @Test
    void getMyRatingByWorldAndUser() {
        // 3번 유저는 1번, 2번 세계관이 아닌 3번 세계관에 별점 1건 (더미 5번)
        WorldRatingsDTO rating = worldRatingsService.getMyRatingByWorldAndUser(3L, 3L);

        assertEquals(5L, rating.getId());
        assertEquals(3L, rating.getUserId());
        assertEquals(3L, rating.getWorldId());
        assertEquals((short) 4, rating.getScore());
    }
}
