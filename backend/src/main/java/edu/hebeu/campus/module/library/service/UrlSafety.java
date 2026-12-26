package edu.hebeu.campus.module.library.service;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;

/**
 * 外部 URL 安全校验：仅允许 http/https，默认拒绝内网、回环、链路本地等地址，降低 SSRF 风险。
 */
final class UrlSafety {

    private UrlSafety() {
    }

    static URI validatePublicHttpUrl(String rawUrl, boolean allowPrivateNetwork) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "URL 不能为空");
        }
        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "URL 格式不合法");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "仅支持 http/https 链接");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "URL 缺少主机名");
        }
        if (!allowPrivateNetwork) {
            if (host.equalsIgnoreCase("localhost") || host.endsWith(".localhost")) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "不允许访问内网地址");
            }
            try {
                for (InetAddress address : InetAddress.getAllByName(host)) {
                    if (isPrivateAddress(address)) {
                        throw new BusinessException(ErrorCode.BAD_REQUEST, "不允许访问内网地址");
                    }
                }
            } catch (UnknownHostException ex) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "无法解析目标主机");
            }
        }
        return uri;
    }

    private static boolean isPrivateAddress(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return true;
        }
        byte[] bytes = address.getAddress();
        if (bytes.length == 16) {
            // IPv6 唯一本地地址 fc00::/7 与 IPv4 映射地址
            int first = bytes[0] & 0xff;
            if ((first & 0xfe) == 0xfc) {
                return true;
            }
            if (address.isLoopbackAddress() || address.isLinkLocalAddress()) {
                return true;
            }
        }
        // CGNAT 100.64.0.0/10
        if (bytes.length == 4) {
            int b0 = bytes[0] & 0xff;
            int b1 = bytes[1] & 0xff;
            if (b0 == 100 && b1 >= 64 && b1 <= 127) {
                return true;
            }
            if (b0 == 169 && b1 == 254) {
                return true;
            }
        }
        return false;
    }
}
