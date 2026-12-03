package com.worldtaletalk.notice.service;

import com.worldtaletalk.notice.dto.NoticesDTO;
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
class NoticesServiceImplTest {
    @Autowired private NoticesService noticesService;
    @PersistenceContext private EntityManager em;

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    @Test
    void getActiveNotices() {
        Page<NoticesDTO> notices = noticesService.getActiveNotices(1);

        assertFalse(notices.isEmpty());
        assertTrue(notices.getContent().stream().allMatch(NoticesDTO::getActive), "비공개 공지가 섞여 있음");
        assertTrue(notices.getTotalElements() < noticesService.getAllNotices(1).getTotalElements(),
                "더미에 비공개 공지가 있으므로 공개 공지 수가 더 적어야 한다");
    }

    @Test
    void getAllNotices() {
        Page<NoticesDTO> notices = noticesService.getAllNotices(1);

        assertEquals(6, notices.getTotalElements()); // 더미 공지 6건
        assertTrue(notices.getContent().stream().anyMatch(n -> !n.getActive()), "비공개 공지도 포함되어야 한다");
    }

    @Test
    void getNotice() {
        NoticesDTO notice = noticesService.getNotice(2L);

        assertEquals(2L, notice.getId());
        assertEquals(2L, notice.getAdminId());
        assertEquals("시스템 점검 안내 (완료)", notice.getTitle());
        assertFalse(notice.getActive());
    }

    @Test
    void getNotice_notFound() {
        assertThrows(NoSuchElementException.class, () -> noticesService.getNotice(999L));
    }

    @Test
    void createNotice() {
        long before = noticesService.getAllNotices(1).getTotalElements();
        NoticesDTO noticesDTO = NoticesDTO.builder()
                .adminId(1L)
                .title("title")
                .content("content")
                .active(true)
                .build();

        noticesService.createNotice(noticesDTO);
        flushAndClear();

        Page<NoticesDTO> after = noticesService.getAllNotices(1);
        assertEquals(before + 1, after.getTotalElements());
        NoticesDTO created = after.getContent().stream().filter(n -> "title".equals(n.getTitle())).findFirst().orElseThrow();
        assertEquals("content", created.getContent());
        assertEquals(1L, created.getAdminId());
        assertTrue(created.getActive());
    }

    @Test
    void modifyNotice() {
        NoticesDTO noticesDTO = NoticesDTO.builder()
                .id(2L)
                .adminId(2L)
                .title("test")
                .content("content")
                .active(true)
                .build();

        noticesService.modifyNotice(noticesDTO);
        flushAndClear();

        NoticesDTO modified = noticesService.getNotice(2L);
        assertEquals("test", modified.getTitle());
        assertEquals("content", modified.getContent());
        assertTrue(modified.getActive()); // 더미에서는 false 였다
    }

    @Test
    void modifyNotice_otherAdmin() {
        // 2번 공지의 작성자는 2번 관리자라서 1번 관리자는 수정할 수 없다
        NoticesDTO noticesDTO = NoticesDTO.builder().id(2L).adminId(1L).title("test").content("content").active(true).build();

        assertThrows(IllegalStateException.class, () -> noticesService.modifyNotice(noticesDTO));
    }

    @Test
    void deleteNotice() {
        noticesService.deleteNotice(2L);
        flushAndClear();

        assertThrows(NoSuchElementException.class, () -> noticesService.getNotice(2L));
        assertEquals(5, noticesService.getAllNotices(1).getTotalElements());
    }
}
