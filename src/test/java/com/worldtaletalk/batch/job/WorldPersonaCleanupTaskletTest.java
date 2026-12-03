package com.worldtaletalk.batch.job;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.batch.repeat.RepeatStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 더미 데이터에는 삭제 대기(deleted_at) 중인 세계관/페르소나가 없어서 아무것도 삭제하지 않고 끝난다.
 * 실제 삭제 동작은 WorldPersonaPurgeJdbcServiceTest 에서 검증한다.
 */
@Slf4j
@Transactional
@SpringBootTest
class WorldPersonaCleanupTaskletTest {
    @Autowired private WorldPersonaCleanupTasklet worldPersonaCleanupTasklet;

    @Test
    void execute() throws Exception {
        assertEquals(RepeatStatus.FINISHED, worldPersonaCleanupTasklet.execute(null, null));
    }
}
