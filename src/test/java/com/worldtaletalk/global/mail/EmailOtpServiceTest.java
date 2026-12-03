package com.worldtaletalk.global.mail;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 메일은 실제로 보내지 않고 JavaMailSender 를 Mock 으로 바꿔서 발송 내용을 검증한다.
 * OTP 와 재전송 쿨다운은 Redis 에 저장되므로 테스트 전후로 해당 키를 지운다.
 */
@Slf4j
@SpringBootTest
class EmailOtpServiceTest {
    private static final Long USER_ID = 1L;
    private static final String NEW_EMAIL = "vcg2582@gmail.com";

    @Autowired private EmailOtpService emailOtpService;
    @Autowired private StringRedisTemplate redisTemplate;
    @MockitoBean private JavaMailSender mailSender;

    @BeforeEach
    @AfterEach
    void clearRedis() {
        redisTemplate.delete(List.of("email:otp:" + USER_ID, "email:otp:cooldown:" + USER_ID));
    }

    // 발송된 메일 본문에서 6자리 인증코드를 꺼낸다
    private String sentCode() {
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        Matcher matcher = Pattern.compile("인증코드: (\\d+)").matcher(captor.getValue().getText());
        assertTrue(matcher.find(), "메일 본문에 인증코드가 없음");
        return matcher.group(1);
    }

    @Test
    void sendOtp() {
        emailOtpService.sendOtp(USER_ID, NEW_EMAIL);

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        SimpleMailMessage message = captor.getValue();
        assertArrayEquals(new String[]{NEW_EMAIL}, message.getTo());
        assertEquals("[world-tale-talk] 이메일 변경 인증코드", message.getSubject());
        assertTrue(Pattern.compile("인증코드: \\d{6}\\(4분간 유효합니다\\)").matcher(message.getText()).find());
    }

    @Test
    void sendOtp_cooldown() {
        emailOtpService.sendOtp(USER_ID, NEW_EMAIL);

        // 재전송 쿨다운 중에는 다시 보낼 수 없고 메일도 한 번만 발송된다
        assertThrows(IllegalStateException.class, () -> emailOtpService.sendOtp(USER_ID, NEW_EMAIL));
        verify(mailSender, times(1)).send(any(SimpleMailMessage.class));
    }

    @Test
    void sendOtp_existingEmail() {
        // 더미 관리자 이메일은 이미 사용 중
        assertThrows(IllegalArgumentException.class, () -> emailOtpService.sendOtp(USER_ID, "admin1@world.com"));
        verify(mailSender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void verifyOtp() {
        emailOtpService.sendOtp(USER_ID, NEW_EMAIL);
        String code = sentCode();

        assertFalse(emailOtpService.verifyOtp(USER_ID, NEW_EMAIL, "000000".equals(code) ? "111111" : "000000"));
        assertFalse(emailOtpService.verifyOtp(USER_ID, "other@example.com", code)); // 다른 이메일로는 검증 불가
        assertTrue(emailOtpService.verifyOtp(USER_ID, NEW_EMAIL, code));
        assertFalse(emailOtpService.verifyOtp(USER_ID, NEW_EMAIL, code), "인증에 성공한 코드는 다시 쓸 수 없다");
    }
}
