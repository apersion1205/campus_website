package edu.hebeu.campus.module.library.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.config.PaidResourceProperties;
import edu.hebeu.campus.infra.AesGcmCrypto;
import edu.hebeu.campus.module.library.dto.ResourceDtos.CredentialStatus;
import edu.hebeu.campus.module.library.dto.ResourceDtos.PaidAccessView;
import edu.hebeu.campus.module.library.dto.ResourceDtos.PaidResourceRequest;
import edu.hebeu.campus.module.library.dto.ResourceDtos.PaidResourceView;
import edu.hebeu.campus.module.library.entity.PaidResource;
import edu.hebeu.campus.module.library.entity.UserPaidCredential;
import edu.hebeu.campus.module.library.mapper.PaidResourceMapper;
import edu.hebeu.campus.module.library.mapper.UserPaidCredentialMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

/**
 * 正版/付费软件与资源目录：
 * <ul>
 *   <li>默认仅提供官方页面入口（LINK_ONLY），用户使用本人在官方平台的账号登录/购买下载，平台不经手账号密码；</li>
 *   <li>对提供官方 API 的平台（PERSONAL_TOKEN），用户可提交本人账号的个人访问令牌/授权码，
 *       后端调用官方校验接口确认有效后以 AES-GCM 加密落库，仅用于判断是否可前往官方页面下载。</li>
 * </ul>
 * 平台不保存任何第三方账号密码，也不代理下载或分享付费软件安装包。
 */
@Service
public class PaidResourceService {

    private static final Logger log = LoggerFactory.getLogger(PaidResourceService.class);
    public static final String TYPE_LINK_ONLY = "LINK_ONLY";
    public static final String TYPE_PERSONAL_TOKEN = "PERSONAL_TOKEN";
    public static final String STATUS_APPROVED = "APPROVED";
    public static final String STATUS_HIDDEN = "HIDDEN";

    private final PaidResourceMapper resourceMapper;
    private final UserPaidCredentialMapper credentialMapper;
    private final PaidResourceProperties properties;
    private final AesGcmCrypto crypto;
    private final HttpClient httpClient;

    public PaidResourceService(PaidResourceMapper resourceMapper,
                               UserPaidCredentialMapper credentialMapper,
                               PaidResourceProperties properties) {
        this.resourceMapper = resourceMapper;
        this.credentialMapper = credentialMapper;
        this.properties = properties;
        this.crypto = new AesGcmCrypto(properties.credentialKeyOrDefault());
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    // ---------- 公开 / 后台目录 ----------

    public List<PaidResourceView> listPublic() {
        return resourceMapper.selectList(Wrappers.<PaidResource>lambdaQuery()
                        .eq(PaidResource::getStatus, STATUS_APPROVED)
                        .orderByAsc(PaidResource::getSortOrder, PaidResource::getId))
                .stream().map(r -> toView(r, false)).toList();
    }

    public List<PaidResourceView> listAdmin() {
        return resourceMapper.selectList(Wrappers.<PaidResource>lambdaQuery()
                        .orderByAsc(PaidResource::getSortOrder, PaidResource::getId))
                .stream().map(r -> toView(r, true)).toList();
    }

    public PaidResourceView create(PaidResourceRequest request) {
        PaidResource resource = new PaidResource();
        applyRequest(resource, request);
        resourceMapper.insert(resource);
        return toView(resource, true);
    }

    public PaidResourceView update(Long id, PaidResourceRequest request) {
        PaidResource resource = requireResource(id);
        applyRequest(resource, request);
        resourceMapper.updateById(resource);
        return toView(resource, true);
    }

    public void delete(Long id) {
        requireResource(id);
        resourceMapper.deleteById(id);
    }

    private void applyRequest(PaidResource resource, PaidResourceRequest request) {
        String credentialType = request.credentialType() == null || request.credentialType().isBlank()
                ? TYPE_LINK_ONLY : request.credentialType();
        validateHttpUrl(request.officialUrl(), "官方链接");
        if (TYPE_PERSONAL_TOKEN.equals(credentialType)) {
            if (request.verifyUrl() == null || request.verifyUrl().isBlank()) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "PERSONAL_TOKEN 类型必须配置官方凭证校验接口");
            }
            validateHttpUrl(request.verifyUrl(), "官方校验接口");
        }
        resource.setName(request.name().trim());
        resource.setVendor(request.vendor() == null || request.vendor().isBlank() ? null : request.vendor().trim());
        resource.setDescription(request.description() == null || request.description().isBlank()
                ? null : request.description().trim());
        resource.setOfficialUrl(request.officialUrl().trim());
        resource.setCredentialType(credentialType);
        resource.setVerifyUrl(TYPE_PERSONAL_TOKEN.equals(credentialType) ? request.verifyUrl().trim() : null);
        resource.setRequiresAccount(Boolean.FALSE.equals(request.requiresAccount())
                && TYPE_LINK_ONLY.equals(credentialType) ? 0 : 1);
        resource.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        resource.setStatus(request.status() == null ? STATUS_APPROVED : request.status());
    }

    private void validateHttpUrl(String rawUrl, String fieldName) {
        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, fieldName + "格式不合法");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!(scheme.equals("http") || scheme.equals("https")) || uri.getHost() == null) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, fieldName + "必须为 http/https 地址");
        }
    }

    private PaidResource requireResource(Long id) {
        PaidResource resource = resourceMapper.selectById(id);
        if (resource == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "资源不存在");
        }
        return resource;
    }

    private PaidResource requireApproved(Long id) {
        PaidResource resource = resourceMapper.selectById(id);
        if (resource == null || !STATUS_APPROVED.equals(resource.getStatus())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "资源不存在或已下架");
        }
        return resource;
    }

    private static PaidResourceView toView(PaidResource r, boolean includeVerifyUrl) {
        return new PaidResourceView(r.getId(), r.getName(), r.getVendor(), r.getDescription(), r.getOfficialUrl(),
                r.getCredentialType(), includeVerifyUrl ? r.getVerifyUrl() : null,
                r.getRequiresAccount() != null && r.getRequiresAccount() == 1,
                r.getSortOrder(), r.getStatus());
    }

    // ---------- 用户个人凭证 ----------

    public CredentialStatus credentialStatus(Long userId, Long resourceId) {
        PaidResource resource = requireApproved(resourceId);
        if (!TYPE_PERSONAL_TOKEN.equals(resource.getCredentialType())) {
            return new CredentialStatus(resourceId, true, false, false, null, null);
        }
        UserPaidCredential credential = findCredential(userId, resourceId);
        if (credential == null) {
            return new CredentialStatus(resourceId, false, false, false, null, null);
        }
        return new CredentialStatus(resourceId, false, true,
                credential.getVerified() != null && credential.getVerified() == 1,
                credential.getCredentialHint(), credential.getVerifiedAt());
    }

    /**
     * 绑定用户本人已购账号的个人令牌/授权码：先调用官方校验接口确认有效，再加密落库；不保存账号密码。
     */
    public CredentialStatus bindCredential(Long userId, Long resourceId, String rawCredential) {
        PaidResource resource = requireApproved(resourceId);
        if (!TYPE_PERSONAL_TOKEN.equals(resource.getCredentialType())) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "该资源无需绑定凭证，请使用本人账号前往官网登录下载");
        }
        if (resource.getVerifyUrl() == null || resource.getVerifyUrl().isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "该资源未配置官方校验接口，请前往官网下载");
        }
        String credential = rawCredential == null ? "" : rawCredential.trim();
        if (credential.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "授权凭证不能为空");
        }
        if (credential.length() > 4096) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "授权凭证过长");
        }
        if (!verifyWithOfficialApi(resource.getVerifyUrl(), credential)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "个人凭证校验失败，请确认使用的是本人账号有效的官方令牌或授权码");
        }
        String cipher = crypto.encrypt(credential);
        String hint = credential.length() <= 4 ? "****" : "****" + credential.substring(credential.length() - 4);
        UserPaidCredential existing = findCredential(userId, resourceId);
        if (existing == null) {
            UserPaidCredential entity = new UserPaidCredential();
            entity.setUserId(userId);
            entity.setResourceId(resourceId);
            entity.setCredentialCipher(cipher);
            entity.setCredentialHint(hint);
            entity.setVerified(1);
            entity.setVerifiedAt(LocalDateTime.now());
            credentialMapper.insert(entity);
        } else {
            existing.setCredentialCipher(cipher);
            existing.setCredentialHint(hint);
            existing.setVerified(1);
            existing.setVerifiedAt(LocalDateTime.now());
            credentialMapper.updateById(existing);
        }
        log.info("用户 {} 完成付费资源 {} 的个人凭证校验", userId, resourceId);
        return new CredentialStatus(resourceId, false, true, true, hint, LocalDateTime.now());
    }

    public void unbindCredential(Long userId, Long resourceId) {
        requireApproved(resourceId);
        credentialMapper.delete(Wrappers.<UserPaidCredential>lambdaQuery()
                .eq(UserPaidCredential::getUserId, userId)
                .eq(UserPaidCredential::getResourceId, resourceId));
    }

    /**
     * 获取官方下载入口：LINK_ONLY 直接返回官网地址；PERSONAL_TOKEN 需已绑定并通过官方校验。
     */
    public PaidAccessView access(Long userId, Long resourceId) {
        PaidResource resource = requireApproved(resourceId);
        if (!TYPE_PERSONAL_TOKEN.equals(resource.getCredentialType())) {
            return new PaidAccessView(resourceId, resource.getName(), resource.getOfficialUrl(), TYPE_LINK_ONLY,
                    false, "请使用本人账号前往官方页面登录后下载");
        }
        UserPaidCredential credential = findCredential(userId, resourceId);
        if (credential == null || credential.getVerified() == null || credential.getVerified() != 1) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "请先绑定并校验本人已购账号的个人令牌后再下载");
        }
        return new PaidAccessView(resourceId, resource.getName(), resource.getOfficialUrl(), TYPE_PERSONAL_TOKEN,
                true, "已通过官方接口校验，请使用本人账号前往官方页面下载");
    }

    private boolean verifyWithOfficialApi(String verifyUrl, String credential) {
        URI uri;
        try {
            uri = UrlSafety.validatePublicHttpUrl(verifyUrl, properties.allowPrivateNetworkOrDefault());
        } catch (BusinessException ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "官方校验接口地址不合法");
        }
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", "Bearer " + credential)
                .header("Accept", "application/json")
                .header("User-Agent", "Mozilla/5.0 (compatible; CampusWebsite/1.0)")
                .GET()
                .build();
        try {
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            int status = response.statusCode();
            if (status >= 200 && status < 300) {
                return true;
            }
            if (status == 401 || status == 403 || status == 404) {
                return false;
            }
            throw new BusinessException(ErrorCode.EXTERNAL_UNAVAILABLE, "官方校验服务暂不可用（HTTP " + status + "）");
        } catch (BusinessException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.EXTERNAL_UNAVAILABLE, "官方校验服务暂不可用");
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.EXTERNAL_UNAVAILABLE, "官方校验服务暂不可用，请稍后重试");
        }
    }

    private UserPaidCredential findCredential(Long userId, Long resourceId) {
        return credentialMapper.selectOne(Wrappers.<UserPaidCredential>lambdaQuery()
                .eq(UserPaidCredential::getUserId, userId)
                .eq(UserPaidCredential::getResourceId, resourceId));
    }
}
