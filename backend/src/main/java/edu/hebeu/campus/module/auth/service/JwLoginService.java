package edu.hebeu.campus.module.auth.service;

import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.auth.dto.LoginCodeResponse;
import edu.hebeu.campus.module.jw.dto.JwDtos.JwStudentProfile;
import edu.hebeu.campus.module.jw.service.JwAdapter;
import edu.hebeu.campus.module.system.entity.SysUser;
import edu.hebeu.campus.module.system.service.UserAccountService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 正方教务账号登录编排：以正方 V9 教务系统能否登录作为本平台的登录依据。
 * <p>
 * 流程：按教务账号建号/取号 → 调用教务适配器用真实账号密码登录正方（同时建立加密的教务会话，
 * 登录后即可直接查询课表/考试/成绩）→ 生成一次性登录码。密码仅用于本次登录，不落库、不记录日志。
 * 教务登录失败时抛出异常，事务回滚，不会留下新建账号或会话，也不会签发登录码。
 */
@Service
public class JwLoginService {

    private static final Logger log = LoggerFactory.getLogger(JwLoginService.class);

    private final JwAdapter jwAdapter;
    private final UserAccountService accountService;
    private final LoginCodeStore loginCodeStore;

    public JwLoginService(JwAdapter jwAdapter,
                          UserAccountService accountService,
                          LoginCodeStore loginCodeStore) {
        this.jwAdapter = jwAdapter;
        this.accountService = accountService;
        this.loginCodeStore = loginCodeStore;
    }

    public boolean isEnabled() {
        return true;
    }

    @Transactional
    public LoginCodeResponse login(String username, String password) {
        String account = username == null ? "" : username.trim();
        if (account.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "教务账号不能为空");
        }
        if (password == null || password.isEmpty()) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "教务密码不能为空");
        }
        SysUser user = accountService.findOrCreateFromSso(account, null, null, null);
        accountService.requireActiveUser(user.getId());
        try {
            jwAdapter.bind(user.getId(), account, password);
        } catch (RuntimeException ex) {
            log.warn("正方教务登录失败，账号={}: {}", account, ex.getMessage());
            throw ex;
        }
        // 登录成功后顺带抓取教务学籍信息，自动补全姓名、学院、专业（失败不影响登录）
        try {
            JwStudentProfile profile = jwAdapter.fetchProfile(user.getId());
            if (profile != null) {
                accountService.syncStudentProfile(user.getId(), profile.name(), profile.college(), profile.major());
            }
        } catch (RuntimeException ex) {
            log.warn("同步教务学籍信息失败 userId={}: {}", user.getId(), ex.getMessage());
        }
        String code = loginCodeStore.create(user.getId());
        return new LoginCodeResponse(code);
    }
}
