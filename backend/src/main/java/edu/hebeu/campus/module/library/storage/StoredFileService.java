package edu.hebeu.campus.module.library.storage;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.library.entity.FileObject;
import edu.hebeu.campus.module.library.mapper.FileObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 通用附件入库：校验扩展名与大小，写入 MinIO 并记录 file_object。
 */
@Service
public class StoredFileService {

    /** 与资料附件一致的文档/电子书/代码/图片类型白名单 */
    public static final Set<String> DOCUMENT_EXT = Set.of(
            "md", "markdown", "txt", "pdf", "epub", "mobi", "azw3", "djvu", "fb2", "rtf", "odt",
            "doc", "docx", "ppt", "pptx", "xls", "xlsx",
            "zip", "rar", "7z", "java", "py", "c", "cpp", "h", "js", "ts", "json", "xml", "yml", "yaml",
            "png", "jpg", "jpeg", "gif", "webp");

    /** 树洞图片允许的类型 */
    public static final Set<String> IMAGE_EXT = Set.of("png", "jpg", "jpeg", "gif", "webp");

    private final FileStorageService storageService;
    private final FileObjectMapper fileObjectMapper;

    public StoredFileService(FileStorageService storageService, FileObjectMapper fileObjectMapper) {
        this.storageService = storageService;
        this.fileObjectMapper = fileObjectMapper;
    }

    public FileObject store(MultipartFile file, Long uploaderId, String dirPrefix, Set<String> allowedExt, long maxSize) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "文件不能为空");
        }
        if (file.getSize() > maxSize) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "单个文件不能超过 " + (maxSize / 1024 / 1024) + "MB");
        }
        String original = file.getOriginalFilename() == null ? "file" : file.getOriginalFilename();
        original = original.substring(Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\')) + 1);
        if (original.isBlank()) {
            original = "file";
        }
        String ext = "";
        int dot = original.lastIndexOf('.');
        if (dot >= 0) {
            ext = original.substring(dot + 1).toLowerCase(Locale.ROOT);
        }
        if (!allowedExt.contains(ext)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持的文件类型: " + (ext.isEmpty() ? original : ext));
        }
        try {
            byte[] bytes = file.getBytes();
            String objectKey = dirPrefix + "/" + LocalDate.now() + "/" + UUID.randomUUID().toString().replace("-", "") + "." + ext;
            storageService.upload(objectKey, new ByteArrayInputStream(bytes), bytes.length, file.getContentType());
            FileObject fileObject = new FileObject();
            fileObject.setObjectKey(objectKey);
            fileObject.setOriginalName(original);
            fileObject.setSize((long) bytes.length);
            fileObject.setMime(file.getContentType());
            fileObject.setSha256(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
            fileObject.setUploaderId(uploaderId);
            fileObjectMapper.insert(fileObject);
            return fileObject;
        } catch (IOException | NoSuchAlgorithmException ex) {
            throw new IllegalStateException("保存文件失败", ex);
        }
    }
}
