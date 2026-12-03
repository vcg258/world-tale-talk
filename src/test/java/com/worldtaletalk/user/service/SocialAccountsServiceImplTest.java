package com.worldtaletalk.user.service;

import com.worldtaletalk.user.domain.socialaccounts.SocialProvider;
import com.worldtaletalk.user.dto.SocialAccountsDTO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;

@Slf4j
@Transactional
@SpringBootTest
class SocialAccountsServiceImplTest {
    @Autowired private SocialAccountsService socialAccountsService;
    @PersistenceContext private EntityManager em;

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    @Test
    void getSocialAccount() {
        SocialAccountsDTO account = socialAccountsService.getSocialAccount(SocialProvider.GOOGLE, "google_oauth_unique_id_1111");

        assertEquals(3L, account.getUserId());
        assertEquals(SocialProvider.GOOGLE, account.getProvider());
        assertEquals("google_oauth_unique_id_1111", account.getProviderId());
    }

    @Test
    void getSocialAccount_notFound() {
        assertNull(socialAccountsService.getSocialAccount(SocialProvider.GOOGLE, "test1"));
    }

    @Test
    void getSocialAccountsByUserId() {
        List<SocialAccountsDTO> accounts = socialAccountsService.getSocialAccountsByUserId(3L);

        assertEquals(2, accounts.size()); // 더미: GOOGLE, KAKAO
        assertTrue(accounts.stream().map(SocialAccountsDTO::getProvider)
                .toList().containsAll(List.of(SocialProvider.GOOGLE, SocialProvider.KAKAO)));
    }

    @Test
    void createSocialAccount() {
        SocialAccountsDTO socialAccountsDTO = SocialAccountsDTO.builder()
                .provider(SocialProvider.GOOGLE)
                .providerId("test")
                .userId(1L)
                .build();

        socialAccountsService.createSocialAccount(socialAccountsDTO);
        flushAndClear();

        SocialAccountsDTO saved = socialAccountsService.getSocialAccount(SocialProvider.GOOGLE, "test");
        assertNotNull(saved);
        assertEquals(1L, saved.getUserId());
        assertEquals(1, socialAccountsService.getSocialAccountsByUserId(1L).size());
    }

    @Test
    void createSocialAccount_userNotFound() {
        SocialAccountsDTO socialAccountsDTO = SocialAccountsDTO.builder()
                .provider(SocialProvider.GOOGLE).providerId("test").userId(999L).build();

        assertThrows(NoSuchElementException.class, () -> socialAccountsService.createSocialAccount(socialAccountsDTO));
    }

    @Test
    void deleteSocialAccount() {
        // 더미: 4번 소셜 계정은 5번 유저의 KAKAO
        socialAccountsService.deleteSocialAccount(4L, 5L);
        flushAndClear();

        assertTrue(socialAccountsService.getSocialAccountsByUserId(5L).isEmpty());
        assertNull(socialAccountsService.getSocialAccount(SocialProvider.KAKAO, "kakao_oauth_unique_id_4444"));
    }

    @Test
    void deleteSocialAccount_otherUser() {
        // 4번 소셜 계정은 5번 유저 소유라서 3번 유저가 해제할 수 없다
        assertThrows(AccessDeniedException.class, () -> socialAccountsService.deleteSocialAccount(4L, 3L));
    }
}
