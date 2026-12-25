package edu.hebeu.campus.module.library.service;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.dto.ExtrasDtos.PlatformRequest;
import edu.hebeu.campus.module.library.entity.LearningPlatform;
import edu.hebeu.campus.module.library.mapper.LearningPlatformMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PlatformServiceTest {

    private final LearningPlatformMapper mapper = mock(LearningPlatformMapper.class);
    private final PlatformService service = new PlatformService(mapper);

    private LearningPlatform platform(Long id, String status) {
        LearningPlatform p = new LearningPlatform();
        p.setId(id);
        p.setName("平台");
        p.setStatus(status);
        return p;
    }

    @Test
    void submitCreatesPendingApplication() {
        LearningPlatform created = service.submit(5L, new PlatformRequest(" Codeforces ", " ", " https://codeforces.com ", null));

        assertEquals("Codeforces", created.getName());
        assertNull(created.getDescription());
        assertEquals("https://codeforces.com", created.getUrl());
        assertEquals(PlatformService.STATUS_PENDING, created.getStatus());
        assertEquals(5L, created.getSubmittedBy());
        assertEquals(0, created.getSortOrder());
        verify(mapper).insert(created);
    }

    @Test
    void approveAllowsPendingOrRejected() {
        LearningPlatform pending = platform(1L, PlatformService.STATUS_PENDING);
        when(mapper.selectById(1L)).thenReturn(pending);
        assertEquals(PlatformService.STATUS_APPROVED, service.approve(1L, 9L).getStatus());
        assertEquals(9L, pending.getReviewerId());

        LearningPlatform approved = platform(2L, PlatformService.STATUS_APPROVED);
        when(mapper.selectById(2L)).thenReturn(approved);
        assertEquals(ErrorCode.ILLEGAL_STATE, assertThrows(BusinessException.class,
                () -> service.approve(2L, 9L)).getErrorCode());

        LearningPlatform rejected = platform(3L, PlatformService.STATUS_REJECTED);
        when(mapper.selectById(3L)).thenReturn(rejected);
        assertEquals(PlatformService.STATUS_APPROVED, service.approve(3L, 9L).getStatus());
    }

    @Test
    void rejectOnlyPending() {
        when(mapper.selectById(1L)).thenReturn(platform(1L, PlatformService.STATUS_PENDING));
        assertEquals(PlatformService.STATUS_REJECTED, service.reject(1L, 9L).getStatus());

        when(mapper.selectById(2L)).thenReturn(platform(2L, PlatformService.STATUS_APPROVED));
        assertEquals(ErrorCode.ILLEGAL_STATE, assertThrows(BusinessException.class,
                () -> service.reject(2L, 9L)).getErrorCode());
    }

    @Test
    void hideMissingPlatformNotFound() {
        when(mapper.selectById(404L)).thenReturn(null);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.hide(404L, 1L)).getErrorCode());
        verify(mapper, never()).updateById(any(LearningPlatform.class));
    }

    @Test
    void hideApprovedPlatform() {
        LearningPlatform approved = platform(2L, PlatformService.STATUS_APPROVED);
        when(mapper.selectById(2L)).thenReturn(approved);
        assertEquals(PlatformService.STATUS_HIDDEN, service.hide(2L, 9L).getStatus());
    }

    @Test
    void queriesReturnMapperResults() {
        when(mapper.selectList(any())).thenReturn(List.of(platform(1L, PlatformService.STATUS_APPROVED)));
        assertEquals(1, service.listApproved().size());
        assertEquals(1, service.mine(5L).size());
        assertEquals(1, service.listForAdmin("PENDING").size());
        assertEquals(1, service.listForAdmin(null).size());
        assertTrue(service.listApproved().size() == 1);
    }
}
