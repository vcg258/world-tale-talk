package com.worldtaletalk.statistics.service;

import com.worldtaletalk.statistics.dto.AdminDashboardStatsDTO;
import com.worldtaletalk.statistics.dto.WorldStatsDTO;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@Slf4j
@Transactional
@SpringBootTest
class AdminStatsServiceImplTest {
    @Autowired private AdminStatsService adminStatsService;

    @Test
    void getDashboardStats() {
        AdminDashboardStatsDTO stats = adminStatsService.getDashboardStats();

        // 더미: 유저 6, 세계관 4, 진행 중 세션 1, 처리 대기 신고 2
        assertEquals(6, stats.getUserCount());
        assertEquals(4, stats.getWorldCount());
        assertEquals(1, stats.getActiveSessionCount());
        assertEquals(2, stats.getPendingReportCount());
    }

    @Test
    void getWorldStats() {
        List<WorldStatsDTO> all = adminStatsService.getWorldStats();
        // 삭제된 세계관 통계(deleted_worlds)는 다른 테스트가 남길 수 있어서 삭제되지 않은 세계관만 확인한다
        List<WorldStatsDTO> stats = all.stream().filter(s -> !s.isDeleted()).toList();

        assertEquals(4, stats.size());
        // 세션 수 많은 순
        for (int i = 1; i < all.size(); i++) {
            assertTrue(all.get(i - 1).getTotalSessions() >= all.get(i).getTotalSessions());
        }
        // 더미: 1번 세계관 세션 3개(완결 2, 포기 1)
        WorldStatsDTO world1 = stats.stream().filter(s -> Long.valueOf(1L).equals(s.getWorldId())).findFirst().orElseThrow();
        assertEquals("엘프헤임의 몰락", world1.getWorldName());
        assertEquals(3, world1.getTotalSessions());
        assertEquals(2, world1.getCompletedSessions());
        assertEquals(1, world1.getAbandonedSessions());
    }
}
