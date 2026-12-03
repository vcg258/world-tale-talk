package com.worldtaletalk;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
class WorldTaleTalkApplicationTests {

    @Autowired private ApplicationContext context;

    @Test
    void contextLoads() {
        assertNotNull(context);
        // Flyway 마이그레이션까지 끝나고 핵심 서비스 빈이 등록되어 있어야 한다
        assertTrue(context.containsBean("worldsServiceImpl"));
        assertTrue(context.containsBean("storyServiceImpl"));
    }

}
