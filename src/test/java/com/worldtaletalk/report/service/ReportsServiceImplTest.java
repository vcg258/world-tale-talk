package com.worldtaletalk.report.service;

import com.worldtaletalk.report.domain.ReportStatus;
import com.worldtaletalk.report.domain.ReportTargetType;
import com.worldtaletalk.report.dto.ReportsDTO;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@Slf4j
@Transactional
@SpringBootTest
class ReportsServiceImplTest {
    @Autowired private ReportsService reportsService;
    @PersistenceContext private EntityManager em;

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    private ReportsDTO findReport(Long id) {
        return reportsService.getReports(null, 1).getContent().stream()
                .filter(r -> r.getId().equals(id)).findFirst().orElse(null);
    }

    @Test
    void getReports() {
        Page<ReportsDTO> reports = reportsService.getReports(null, 1);

        assertEquals(5, reports.getTotalElements()); // 더미 신고 5건
    }

    @Test
    void getReports_byStatus() {
        Page<ReportsDTO> pending = reportsService.getReports(ReportStatus.PENDING, 1);

        assertEquals(2, pending.getTotalElements()); // 더미: 1번, 3번
        assertTrue(pending.getContent().stream().allMatch(r -> r.getStatus() == ReportStatus.PENDING));
    }

    @Test
    void addReport() {
        ReportsDTO reportsDTO = ReportsDTO.builder()
                .targetType(ReportTargetType.REVIEW)
                .targetId(3L)
                .reason("test")
                .userId(3L)
                .build();

        reportsService.addReport(reportsDTO);
        flushAndClear();

        Page<ReportsDTO> reports = reportsService.getReports(null, 1);
        assertEquals(6, reports.getTotalElements());
        ReportsDTO saved = reports.getContent().stream()
                .filter(r -> "test".equals(r.getReason())).findFirst().orElseThrow();
        assertEquals(ReportTargetType.REVIEW, saved.getTargetType());
        assertEquals(3L, saved.getTargetId());
        assertEquals(3L, saved.getUserId());
        assertEquals(ReportStatus.PENDING, saved.getStatus());
        assertNull(saved.getHandledAt());
    }

    @Test
    void addReport_duplicate() {
        // 더미: 3번 유저는 이미 2번 리뷰를 신고했다
        ReportsDTO reportsDTO = ReportsDTO.builder()
                .targetType(ReportTargetType.REVIEW).targetId(2L).reason("test").userId(3L).build();

        assertThrows(IllegalStateException.class, () -> reportsService.addReport(reportsDTO));
    }

    @Test
    void handleReport() {
        ReportsDTO reportsDTO = ReportsDTO.builder()
                .id(1L)
                .adminId(1L)
                .status(ReportStatus.RESOLVED)
                .build();

        reportsService.handleReport(reportsDTO);
        flushAndClear();

        ReportsDTO handled = findReport(1L);
        assertEquals(ReportStatus.RESOLVED, handled.getStatus());
        assertEquals(1L, handled.getAdminId());
        assertNotNull(handled.getHandledAt());
    }

    @Test
    void handleReport_alreadyHandled() {
        // 더미: 2번 신고는 이미 처리됨
        ReportsDTO reportsDTO = ReportsDTO.builder().id(2L).adminId(1L).status(ReportStatus.RESOLVED).build();

        assertThrows(IllegalStateException.class, () -> reportsService.handleReport(reportsDTO));
    }

    @Test
    void deleteReport() {
        reportsService.deleteReport(1L);
        flushAndClear();

        assertNull(findReport(1L));
        assertEquals(4, reportsService.getReports(null, 1).getTotalElements());
    }
}
