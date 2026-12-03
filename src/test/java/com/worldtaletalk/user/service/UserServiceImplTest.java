package com.worldtaletalk.user.service;

import com.worldtaletalk.user.domain.socialaccounts.SocialProvider;
import com.worldtaletalk.user.domain.user.UserRole;
import com.worldtaletalk.user.domain.user.UserStatus;
import com.worldtaletalk.user.dto.UserDTO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@Slf4j
@Transactional
@SpringBootTest
class UserServiceImplTest {
    @Autowired private UserService userService;
    @Autowired private SocialAccountsService socialAccountsService;
    @PersistenceContext private EntityManager em;

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    @Test
    void getUser() {
        UserDTO user = userService.getUser(1L);

        assertEquals(1L, user.getId());
        assertEquals("admin", user.getLoginId());
        assertEquals("관리자개리", user.getNickname());
        assertEquals("admin1@world.com", user.getEmail());
        assertEquals(UserRole.ADMIN, user.getRole());
        assertEquals(UserStatus.ACTIVE, user.getStatus());
    }

    @Test
    void getUserByEmail() {
        UserDTO user = userService.getUserByEmail("admin1@world.com");

        assertEquals(1L, user.getId());
        assertNull(userService.getUserByEmail("none@world.com"));
    }

    @Test
    void createUser() {
        UserDTO userDTO = UserDTO.builder()
                .nickname("test")
                .email("test@example.com")
                .build();

        UserDTO created = userService.createUser(userDTO);
        flushAndClear();

        UserDTO saved = userService.getUser(created.getId());
        assertEquals("test", saved.getNickname());
        assertEquals("test@example.com", saved.getEmail());
        assertTrue(userService.existsByEmail("test@example.com"));
        assertTrue(userService.existsByNickname("test"));
    }

    @Test
    void createUser_blankNickname() {
        UserDTO userDTO = UserDTO.builder().nickname(" ").email("test@example.com").build();

        assertThrows(IllegalArgumentException.class, () -> userService.createUser(userDTO));
    }

    @Test
    void deleteUser() {
        userService.deleteUser(2L);
        flushAndClear();

        // 탈퇴하면 개인정보가 익명화되고 상태가 DELETED 로 바뀐다
        UserDTO deleted = userService.getUser(2L);
        assertEquals(UserStatus.DELETED, deleted.getStatus());
        assertEquals("del_2_관리자마크", deleted.getNickname());
        assertEquals("del_2_admin2@world.com", deleted.getEmail());
        assertNull(deleted.getLoginId());
        assertFalse(userService.existsByEmail("admin2@world.com"));
    }

    @Test
    void deleteUser_socialAccounts() {
        // 3번 유저는 소셜 계정이 있다. 탈퇴하면 소셜 연동이 익명화되어 같은 계정으로 조회되지 않는다
        userService.deleteUser(3L);
        flushAndClear();

        assertNull(socialAccountsService.getSocialAccount(SocialProvider.GOOGLE, "google_oauth_unique_id_1111"));
        assertNull(socialAccountsService.getSocialAccount(SocialProvider.KAKAO, "kakao_oauth_unique_id_2222"));
    }
}
