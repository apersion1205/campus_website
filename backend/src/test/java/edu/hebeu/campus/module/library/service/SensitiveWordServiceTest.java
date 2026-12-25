package edu.hebeu.campus.module.library.service;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.dto.LibraryDtos.SensitiveWordRequest;
import edu.hebeu.campus.module.library.entity.SensitiveWord;
import edu.hebeu.campus.module.library.mapper.SensitiveWordMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SensitiveWordServiceTest {

    private final SensitiveWordMapper mapper = mock(SensitiveWordMapper.class);
    private final SensitiveWordService service = new SensitiveWordService(mapper);

    private SensitiveWord word(String text, int enabled) {
        SensitiveWord w = new SensitiveWord();
        w.setWord(text);
        w.setEnabled(enabled);
        return w;
    }

    @Test
    void containsMatchesEnabledWordsIgnoringCaseAndSubstring() {
        when(mapper.selectList(any())).thenReturn(List.of(word("加微信", 1), word("Fuck", 1), word("代写", 0)));
        service.refresh();

        assertTrue(service.contains("请加微信聊"));
        assertTrue(service.contains("xxFUCKxx"));
        assertFalse(service.contains("正常内容"));
        assertFalse(service.contains("代写作业"), "停用的敏感词不生效");
        assertFalse(service.contains(null));
        assertFalse(service.contains(""));
    }

    @Test
    void refreshIgnoresBlankWords() {
        when(mapper.selectList(any())).thenReturn(List.of(word(" ", 1), word(null, 1)));
        service.refresh();
        assertFalse(service.contains("任意内容"));
    }

    @Test
    void afterWordDeletedRefreshRemovesIt() {
        when(mapper.selectList(any())).thenReturn(List.of(word("违规", 1)));
        service.refresh();
        assertTrue(service.contains("违规内容"));

        when(mapper.selectList(any())).thenReturn(List.of());
        service.refresh();
        assertFalse(service.contains("违规内容"));
    }

    @Test
    void createTrimsAndRefreshes() {
        when(mapper.selectList(any())).thenReturn(List.of());
        when(mapper.selectCount(any())).thenReturn(0L);

        SensitiveWord created = service.create(new SensitiveWordRequest("  加微信  ", "引流", null));

        assertEquals("加微信", created.getWord());
        assertEquals(1, created.getEnabled());
        verify(mapper).insert(created);
        verify(mapper, times(1)).selectList(any());
    }

    @Test
    void createRejectsEmptyAndDuplicate() {
        assertEquals(ErrorCode.BAD_REQUEST, assertThrows(BusinessException.class,
                () -> service.create(new SensitiveWordRequest("  ", null, true))).getErrorCode());
        when(mapper.selectCount(any())).thenReturn(1L);
        assertEquals(ErrorCode.CONFLICT, assertThrows(BusinessException.class,
                () -> service.create(new SensitiveWordRequest("加微信", null, true))).getErrorCode());
        verify(mapper, never()).insert(any(SensitiveWord.class));
    }

    @Test
    void createWithDisabledFlagAndDeleteFlow() {
        when(mapper.selectCount(any())).thenReturn(0L);
        when(mapper.selectList(any())).thenReturn(List.of());
        SensitiveWord created = service.create(new SensitiveWordRequest("测试词", null, false));
        assertEquals(0, created.getEnabled());

        SensitiveWord existing = word("测试词", 1);
        existing.setId(5L);
        when(mapper.selectById(5L)).thenReturn(existing);
        service.delete(5L);
        verify(mapper).deleteById(5L);

        when(mapper.selectById(404L)).thenReturn(null);
        assertEquals(ErrorCode.NOT_FOUND, assertThrows(BusinessException.class,
                () -> service.delete(404L)).getErrorCode());
    }

    @Test
    void listDelegatesToMapper() {
        when(mapper.selectList(any())).thenReturn(List.of(word("a", 1)));
        assertEquals(1, service.list().size());
    }
}
