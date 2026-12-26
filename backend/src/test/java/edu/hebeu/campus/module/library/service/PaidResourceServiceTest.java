package edu.hebeu.campus.module.library.service;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.config.PaidResourceProperties;
import edu.hebeu.campus.infra.AesGcmCrypto;
import edu.hebeu.campus.module.library.dto.ResourceDtos.PaidAccessView;
import edu.hebeu.campus.module.library.dto.ResourceDtos.PaidResourceRequest;
import edu.hebeu.campus.module.library.dto.ResourceDtos.PaidResourceView;
import edu.hebeu.campus.module.library.entity.PaidResource;
import edu.hebeu.campus.module.library.entity.UserPaidCredential;
import edu.hebeu.campus.module.library.mapper.PaidResourceMapper;
import edu.hebeu.campus.module.library.mapper.UserPaidCredentialMapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PaidResourceServiceTest {

    private static HttpServer server;
    private static int port;
    private static final AtomicReference<String> receivedAuth = new AtomicReference<>();

    @Mock
    private PaidResourceMapper resourceMapper;
    @Mock
    private UserPaidCredentialMapper credentialMapper;

    private PaidResourceService service;
    private static final String KEY = "unit-test-paid-credential-key-0123456789";

    @BeforeAll
    static void startVerifyServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/verify", (HttpExchange exchange) -> {
            String auth = exchange.getRequestHeaders().getFirst("Authorization");
            receivedAuth.set(auth);
            int status = "Bearer valid-token-1234".equals(auth) ? 200 : 401;
            byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        port = server.getAddress().getPort();
    }

    @AfterAll
    static void stopVerifyServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @BeforeEach
    void setUp() {
        receivedAuth.set(null);
        service = new PaidResourceService(resourceMapper, credentialMapper,
                new PaidResourceProperties(KEY, true));
    }

    private PaidResource linkResource(long id) {
        PaidResource r = new PaidResource();
        r.setId(id);
        r.setName("官方工具");
        r.setOfficialUrl("https://example.com/official");
        r.setCredentialType(PaidResourceService.TYPE_LINK_ONLY);
        r.setRequiresAccount(1);
        r.setStatus(PaidResourceService.STATUS_APPROVED);
        return r;
    }

    private PaidResource tokenResource(long id) {
        PaidResource r = new PaidResource();
        r.setId(id);
        r.setName("官方付费工具");
        r.setOfficialUrl("https://example.com/download");
        r.setVerifyUrl("http://127.0.0.1:" + port + "/verify");
        r.setCredentialType(PaidResourceService.TYPE_PERSONAL_TOKEN);
        r.setRequiresAccount(1);
        r.setStatus(PaidResourceService.STATUS_APPROVED);
        return r;
    }

    @Test
    void linkOnlyResourceRequiresNoCredentialAndReturnsOfficialUrl() {
        when(resourceMapper.selectById(1L)).thenReturn(linkResource(1L));

        var status = service.credentialStatus(100L, 1L);
        assertTrue(status.linkOnly());
        assertFalse(status.bound());

        PaidAccessView access = service.access(100L, 1L);
        assertEquals("https://example.com/official", access.downloadUrl());
        assertEquals("LINK_ONLY", access.credentialType());
        assertFalse(access.verified());

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.bindCredential(100L, 1L, "some-token"));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("无需绑定"));
    }

    @Test
    void bindTokenVerifiesWithOfficialApiAndEncryptsAtRest() {
        when(resourceMapper.selectById(2L)).thenReturn(tokenResource(2L));
        when(credentialMapper.selectOne(any())).thenReturn(null);

        var status = service.bindCredential(100L, 2L, "  valid-token-1234  ");

        assertEquals("Bearer valid-token-1234", receivedAuth.get());
        assertTrue(status.bound());
        assertTrue(status.verified());
        assertEquals("****1234", status.hint());

        ArgumentCaptor<UserPaidCredential> captor = ArgumentCaptor.forClass(UserPaidCredential.class);
        verify(credentialMapper).insert(captor.capture());
        UserPaidCredential saved = captor.getValue();
        assertNotEquals("valid-token-1234", saved.getCredentialCipher());
        assertFalse(saved.getCredentialCipher().contains("valid-token"));
        assertEquals(1, saved.getVerified());
        assertEquals("valid-token-1234", new AesGcmCrypto(KEY).decrypt(saved.getCredentialCipher()));
    }

    @Test
    void bindTokenRejectsInvalidCredentialWithoutSaving() {
        when(resourceMapper.selectById(2L)).thenReturn(tokenResource(2L));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> service.bindCredential(100L, 2L, "wrong-token"));

        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("校验失败"));
        verify(credentialMapper, never()).insert(any(UserPaidCredential.class));
        verify(credentialMapper, never()).updateById(any(UserPaidCredential.class));
    }

    @Test
    void accessRequiresVerifiedCredentialForTokenResource() {
        when(resourceMapper.selectById(2L)).thenReturn(tokenResource(2L));
        when(credentialMapper.selectOne(any())).thenReturn(null);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.access(100L, 2L));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("绑定"));
    }

    @Test
    void accessReturnsOfficialUrlWhenCredentialVerified() {
        when(resourceMapper.selectById(2L)).thenReturn(tokenResource(2L));
        UserPaidCredential entity = new UserPaidCredential();
        entity.setUserId(100L);
        entity.setResourceId(2L);
        entity.setCredentialCipher("cipher");
        entity.setCredentialHint("****1234");
        entity.setVerified(1);
        when(credentialMapper.selectOne(any())).thenReturn(entity);

        PaidAccessView access = service.access(100L, 2L);
        assertEquals("https://example.com/download", access.downloadUrl());
        assertTrue(access.verified());
        assertEquals("PERSONAL_TOKEN", access.credentialType());
    }

    @Test
    void adminValidationRequiresVerifyUrlForTokenTypeAndPublicViewHidesIt() {
        BusinessException ex = assertThrows(BusinessException.class, () -> service.create(
                new PaidResourceRequest("工具", "厂商", "说明", "https://example.com", "PERSONAL_TOKEN",
                        null, true, 1, "APPROVED")));
        assertEquals(ErrorCode.BAD_REQUEST, ex.getErrorCode());
        assertTrue(ex.getMessage().contains("校验接口"));

        PaidResource r = tokenResource(5L);
        r.setSortOrder(1);
        when(resourceMapper.selectList(any())).thenReturn(java.util.List.of(r));
        PaidResourceView publicView = service.listPublic().get(0);
        assertNull(publicView.verifyUrl());
        assertEquals("PERSONAL_TOKEN", publicView.credentialType());
    }
}
