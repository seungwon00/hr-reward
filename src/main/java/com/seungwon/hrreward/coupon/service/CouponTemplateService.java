package com.seungwon.hrreward.coupon.service;

import com.seungwon.hrreward.coupon.domain.CouponTemplate;
import com.seungwon.hrreward.coupon.dto.request.CouponTemplateRequest;
import com.seungwon.hrreward.coupon.dto.response.CouponTemplateResponse;
import com.seungwon.hrreward.coupon.repository.CouponTemplateRepository;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class CouponTemplateService {

    private final CouponTemplateRepository templateRepository;
    private final StoreService storeService;
    private final UserService userService;

    public List<CouponTemplateResponse> getTemplates(Long storeId, boolean includeInactive) {
        return templateRepository.findByStore(storeId, includeInactive).stream()
                .map(CouponTemplateResponse::from)
                .toList();
    }

    @Transactional
    public CouponTemplateResponse create(Long storeId, Long userId, CouponTemplateRequest request) {
        CouponTemplate template = CouponTemplate.create(storeService.getReference(storeId),
                userService.getReference(userId), request.name(), request.description(), request.validDays());
        return CouponTemplateResponse.from(templateRepository.save(template));
    }

    // 이미 지급된 쿠폰은 스냅샷이라 바뀌지 않는다
    @Transactional
    public CouponTemplateResponse update(Long storeId, Long templateId, CouponTemplateRequest request) {
        CouponTemplate template = getTemplate(storeId, templateId);
        template.change(request.name(), request.description(), request.validDays());
        return CouponTemplateResponse.from(template);
    }

    @Transactional
    public CouponTemplateResponse deactivate(Long storeId, Long templateId) {
        CouponTemplate template = getTemplate(storeId, templateId);
        template.deactivate();
        return CouponTemplateResponse.from(template);
    }

    @Transactional
    public CouponTemplateResponse activate(Long storeId, Long templateId) {
        CouponTemplate template = getTemplate(storeId, templateId);
        template.activate();
        return CouponTemplateResponse.from(template);
    }

    // 다른 매장의 templateId면 존재 여부를 드러내지 않도록 404. 보상 규칙도 이 메서드로 쿠폰 종류를 확인한다
    public CouponTemplate getTemplate(Long storeId, Long templateId) {
        return templateRepository.findByIdAndStoreId(templateId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.COUPON_TEMPLATE_NOT_FOUND));
    }
}
