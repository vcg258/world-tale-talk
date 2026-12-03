package com.worldtaletalk.global.security;

import com.worldtaletalk.user.service.SocialAccountsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.lang.annotation.*;

/**
 * @WebMvcTest 는 Filter 빈(OAuth2RememberMeFilter 등)만 읽고 그 의존 빈은 읽지 않으므로
 * 필터가 요구하는 빈을 Mock 으로 채워준다. (UserService 는 각 테스트가 직접 선언)
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@MockitoBean(types = {RememberMeTokenRepository.class, SocialAccountsService.class})
public @interface MockSecurityFilterBeans {
}
