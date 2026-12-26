package edu.hebeu.campus.module.library.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import edu.hebeu.campus.config.ResourceCrawlProperties;
import edu.hebeu.campus.module.library.entity.FileObject;
import edu.hebeu.campus.module.library.entity.Material;
import edu.hebeu.campus.module.library.entity.MaterialAttachment;
import edu.hebeu.campus.module.library.mapper.FileObjectMapper;
import edu.hebeu.campus.module.library.mapper.MaterialAttachmentMapper;
import edu.hebeu.campus.module.library.mapper.MaterialMapper;
import edu.hebeu.campus.module.library.storage.FileStorageService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

/**
 * 开源抓取资料入库：按 source_url 去重，写入 material 及 PDF 附件（MinIO + file_object + material_attachment）。
 */
@Service
public class ResourceMaterialWriter {

    public static final String ORIGIN_CRAWLER = "CRAWLER";

    private final MaterialMapper materialMapper;
    private final MaterialAttachmentMapper attachmentMapper;
    private final FileObjectMapper fileObjectMapper;
    private final FileStorageService fileStorageService;
    private final ResourceCrawlProperties properties;

    public ResourceMaterialWriter(MaterialMapper materialMapper,
                                  MaterialAttachmentMapper attachmentMapper,
                                  FileObjectMapper fileObjectMapper,
                                  FileStorageService fileStorageService,
                                  ResourceCrawlProperties properties) {
        this.materialMapper = materialMapper;
        this.attachmentMapper = attachmentMapper;
        this.fileObjectMapper = fileObjectMapper;
        this.fileStorageService = fileStorageService;
        this.properties = properties;
    }

    public boolean existsBySourceUrl(String sourceUrl) {
        return materialMapper.selectCount(Wrappers.<Material>lambdaQuery().eq(Material::getSourceUrl, sourceUrl)) > 0;
    }

    /**
     * 保存 Markdown 资料；若 source_url 已存在返回 null（跳过）。
     */
    @Transactional
    public Long saveMarkdown(String title, String contentMd, String sourceUrl, String sourceName, String license,
                             boolean approved) {
        if (existsBySourceUrl(sourceUrl)) {
            return null;
        }
        try {
            Material material = baseMaterial(title, sourceUrl, sourceName, license, approved);
            material.setContentMd(contentMd);
            materialMapper.insert(material);
            return material.getId();
        } catch (DuplicateKeyException ex) {
            return null;
        }
    }

    /**
     * 保存 PDF 资料：下载的字节写入 MinIO 并挂载为附件；若 source_url 已存在返回 null（跳过）。
     */
    @Transactional
    public Long savePdf(String fileName, byte[] bytes, String sourceUrl, String sourceName, String license,
                        boolean approved) {
        if (existsBySourceUrl(sourceUrl)) {
            return null;
        }
        String ext = "pdf";
        String mime = "application/pdf";
        String objectKey = "library/crawler/" + LocalDate.now() + "/" + UUID.randomUUID().toString().replace("-", "") + "." + ext;
        fileStorageService.upload(objectKey, new ByteArrayInputStream(bytes), bytes.length, mime);
        FileObject fileObject = new FileObject();
        fileObject.setObjectKey(objectKey);
        fileObject.setOriginalName(safeFileName(fileName));
        fileObject.setSize((long) bytes.length);
        fileObject.setMime(mime);
        try {
            fileObject.setSha256(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
        } catch (Exception ex) {
            throw new IllegalStateException("计算文件摘要失败", ex);
        }
        fileObject.setUploaderId(properties.uploaderIdOrDefault());
        fileObjectMapper.insert(fileObject);

        Material material = baseMaterial(stripExtension(fileName), sourceUrl, sourceName, license, approved);
        try {
            materialMapper.insert(material);
        } catch (DuplicateKeyException ex) {
            return null;
        }
        MaterialAttachment attachment = new MaterialAttachment();
        attachment.setMaterialId(material.getId());
        attachment.setFileId(fileObject.getId());
        attachment.setSortOrder(0);
        attachmentMapper.insert(attachment);
        return material.getId();
    }

    private Material baseMaterial(String title, String sourceUrl, String sourceName, String license, boolean approved) {
        Material material = new Material();
        material.setTitle(truncate(title, 128));
        material.setCategory(MaterialService.CATEGORY_RESOURCE);
        material.setUploaderId(properties.uploaderIdOrDefault());
        material.setOrigin(ORIGIN_CRAWLER);
        material.setSourceUrl(sourceUrl.length() > 512 ? sourceUrl.substring(0, 512) : sourceUrl);
        material.setSourceName(sourceName == null ? null : truncate(sourceName, 128));
        material.setLicense(license == null ? null : truncate(license, 64));
        material.setStatus(approved ? MaterialService.STATUS_APPROVED : MaterialService.STATUS_PENDING);
        return material;
    }

    private static String stripExtension(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return "未命名资料";
        }
        int dot = fileName.lastIndexOf('.');
        String base = dot > 0 ? fileName.substring(0, dot) : fileName;
        return base.isBlank() ? "未命名资料" : base;
    }

    private static String safeFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return "document.pdf";
        }
        String name = fileName.substring(Math.max(fileName.lastIndexOf('/'), fileName.lastIndexOf('\\')) + 1);
        if (name.isBlank()) {
            return "document.pdf";
        }
        if (!name.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            name = name + ".pdf";
        }
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
