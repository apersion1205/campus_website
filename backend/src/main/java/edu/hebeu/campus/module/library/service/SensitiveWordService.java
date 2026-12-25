package edu.hebeu.campus.module.library.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.dto.LibraryDtos.SensitiveWordRequest;
import edu.hebeu.campus.module.library.entity.SensitiveWord;
import edu.hebeu.campus.module.library.mapper.SensitiveWordMapper;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 敏感词服务：内存 DFA（字典树）匹配，词库变更后自动重建。
 */
@Service
public class SensitiveWordService {

    private static final class Node {
        final Map<Character, Node> children = new HashMap<>();
        boolean end;
    }

    private final SensitiveWordMapper mapper;
    private volatile Node root = new Node();

    public SensitiveWordService(SensitiveWordMapper mapper) {
        this.mapper = mapper;
    }

    @PostConstruct
    public synchronized void refresh() {
        Node newRoot = new Node();
        List<SensitiveWord> words = mapper.selectList(Wrappers.<SensitiveWord>lambdaQuery().eq(SensitiveWord::getEnabled, 1));
        for (SensitiveWord sw : words) {
            String word = sw.getWord();
            if (word == null || word.isBlank() || sw.getEnabled() == null || sw.getEnabled() != 1) {
                continue;
            }
            Node node = newRoot;
            for (char ch : word.toLowerCase().toCharArray()) {
                node = node.children.computeIfAbsent(ch, k -> new Node());
            }
            node.end = true;
        }
        this.root = newRoot;
    }

    /** 文本是否命中任意启用中的敏感词（忽略大小写） */
    public boolean contains(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        String lower = text.toLowerCase();
        Node node = root;
        for (int i = 0; i < lower.length(); i++) {
            Node current = root;
            for (int j = i; j < lower.length(); j++) {
                current = current.children.get(lower.charAt(j));
                if (current == null) {
                    break;
                }
                if (current.end) {
                    return true;
                }
            }
        }
        return node != root && node.end;
    }

    public List<SensitiveWord> list() {
        return mapper.selectList(Wrappers.<SensitiveWord>lambdaQuery().orderByAsc(SensitiveWord::getId));
    }

    public SensitiveWord create(SensitiveWordRequest request) {
        String word = request.word().trim();
        if (word.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "敏感词不能为空");
        }
        Long exists = mapper.selectCount(Wrappers.<SensitiveWord>lambdaQuery().eq(SensitiveWord::getWord, word));
        if (exists != null && exists > 0) {
            throw new BusinessException(ErrorCode.CONFLICT, "敏感词已存在");
        }
        SensitiveWord entity = new SensitiveWord();
        entity.setWord(word);
        entity.setCategory(request.category());
        entity.setEnabled(Boolean.FALSE.equals(request.enabled()) ? 0 : 1);
        mapper.insert(entity);
        refresh();
        return entity;
    }

    public void delete(Long id) {
        SensitiveWord word = mapper.selectById(id);
        if (word == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "敏感词不存在");
        }
        mapper.deleteById(id);
        refresh();
    }
}
