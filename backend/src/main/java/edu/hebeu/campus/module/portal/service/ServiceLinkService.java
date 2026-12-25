package edu.hebeu.campus.module.portal.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import edu.hebeu.campus.common.api.ErrorCode;
import edu.hebeu.campus.common.exception.BusinessException;
import edu.hebeu.campus.module.portal.dto.ServiceLinkRequest;
import edu.hebeu.campus.module.portal.entity.ServiceLink;
import edu.hebeu.campus.module.portal.mapper.ServiceLinkMapper;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ServiceLinkService {

    private final ServiceLinkMapper mapper;

    public ServiceLinkService(ServiceLinkMapper mapper) {
        this.mapper = mapper;
    }

    public List<ServiceLink> listEnabled() {
        return mapper.selectList(Wrappers.<ServiceLink>lambdaQuery()
                .eq(ServiceLink::getEnabled, 1)
                .orderByAsc(ServiceLink::getCategory, ServiceLink::getSortOrder, ServiceLink::getId));
    }

    public List<ServiceLink> listAll() {
        return mapper.selectList(Wrappers.<ServiceLink>lambdaQuery()
                .orderByAsc(ServiceLink::getCategory, ServiceLink::getSortOrder, ServiceLink::getId));
    }

    public ServiceLink create(ServiceLinkRequest request) {
        ServiceLink link = new ServiceLink();
        apply(link, request);
        mapper.insert(link);
        return link;
    }

    public ServiceLink update(Long id, ServiceLinkRequest request) {
        ServiceLink link = require(id);
        apply(link, request);
        mapper.updateById(link);
        return link;
    }

    public void delete(Long id) {
        require(id);
        mapper.deleteById(id);
    }

    private ServiceLink require(Long id) {
        ServiceLink link = mapper.selectById(id);
        if (link == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "服务入口不存在");
        }
        return link;
    }

    private void apply(ServiceLink link, ServiceLinkRequest request) {
        link.setName(request.name().trim());
        link.setDescription(request.description());
        link.setUrl(request.url().trim());
        link.setIconUrl(request.iconUrl());
        link.setCategory(request.category());
        link.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        link.setEnabled(Boolean.FALSE.equals(request.enabled()) ? 0 : 1);
    }
}
