package com.worldtaletalk.user.service;

import com.worldtaletalk.user.domain.user.UserStatus;
import com.worldtaletalk.user.dto.UserSuspensionsDTO;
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
class UserSuspensionsServiceImplTest {
    @Autowired private UserSuspensionsService userSuspensionsService;
    @Autowired private UserService userService;
    @PersistenceContext private EntityManager em;

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    @Test
    void getUserSuspensions() {
        Page<UserSuspensionsDTO> suspensions = userSuspensionsService.getUserSuspensions(5L, 1);

        assertEquals(1, suspensions.getTotalElements()); // 더미: 5번 유저 정지 이력 1건
        assertEquals("타인 비방 및 불적절한 채팅 메시지 다수 작성", suspensions.getContent().get(0).getReason());
        assertEquals(0, userSuspensionsService.getUserSuspensions(1L, 1).getTotalElements());
    }

    @Test
    void getUserSuspension() {
        // 현재 유효한(해제되지 않은) 정지 이력
        UserSuspensionsDTO suspension = userSuspensionsService.getUserSuspension(5L);

        assertEquals(5L, suspension.getUserId());
        assertEquals(1L, suspension.getAdminId());
        assertNull(suspension.getLiftedAt());
    }

    @Test
    void getUserSuspension_lifted() {
        // 4번 유저의 정지는 이미 해제되어 현재 유효한 이력이 없다
        assertThrows(NoSuchElementException.class, () -> userSuspensionsService.getUserSuspension(4L));
    }

    @Test
    void addUserSuspension() {
        UserSuspensionsDTO userSuspensionsDTO = UserSuspensionsDTO.builder()
                .userId(3L)
                .adminId(1L)
                .reason("테스트 정지 사유")
                .build();

        userSuspensionsService.addUserSuspension(userSuspensionsDTO);
        flushAndClear();

        assertEquals(UserStatus.SUSPENDED, userService.getUser(3L).getStatus());
        UserSuspensionsDTO saved = userSuspensionsService.getUserSuspension(3L);
        assertEquals("테스트 정지 사유", saved.getReason());
        assertEquals(1L, saved.getAdminId());
        assertNull(saved.getLiftedAt());
    }

    @Test
    void addUserSuspension_alreadySuspended() {
        // 5번 유저는 이미 정지 상태
        UserSuspensionsDTO userSuspensionsDTO = UserSuspensionsDTO.builder().userId(5L).adminId(1L).reason("test").build();

        assertThrows(IllegalArgumentException.class, () -> userSuspensionsService.addUserSuspension(userSuspensionsDTO));
    }

    @Test
    void addUserSuspension_notAdmin() {
        // 일반 유저(3번)는 정지 처리를 할 수 없다
        UserSuspensionsDTO userSuspensionsDTO = UserSuspensionsDTO.builder().userId(4L).adminId(3L).reason("test").build();

        assertThrows(IllegalArgumentException.class, () -> userSuspensionsService.addUserSuspension(userSuspensionsDTO));
    }

    @Test
    void liftUserSuspension() {
        userSuspensionsService.liftUserSuspension(1L);
        flushAndClear();

        assertEquals(UserStatus.ACTIVE, userService.getUser(5L).getStatus());
        assertThrows(NoSuchElementException.class, () -> userSuspensionsService.getUserSuspension(5L));
        assertNotNull(userSuspensionsService.getUserSuspensions(5L, 1).getContent().get(0).getLiftedAt());
    }

    @Test
    void liftUserSuspension_alreadyLifted() {
        // 2번 정지 이력은 이미 해제됨
        assertThrows(IllegalArgumentException.class, () -> userSuspensionsService.liftUserSuspension(2L));
    }
}
