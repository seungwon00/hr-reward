package com.seungwon.hrreward.coupon.service;

import com.seungwon.hrreward.coupon.domain.CouponIcon;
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
        CouponIcon icon = CouponIcon.fromKey(request.iconKey());
        CouponTemplate template = CouponTemplate.create(storeService.getReference(storeId),
                userService.getReference(userId), request.name(), request.description(), request.validDays());
        template.changeIcon(icon);
        return CouponTemplateResponse.from(templateRepository.save(template));
    }

    // 이미 지급된 쿠폰은 스냅샷이라 바뀌지 않는다. 아이콘만 지급된 쿠폰에도 바로 보인다
    @Transactional
    public CouponTemplateResponse update(Long storeId, Long templateId, CouponTemplateRequest request) {
        CouponTemplate template = getTemplate(storeId, templateId);
        template.change(request.name(), request.description(), request.validDays());
        // 생략하면 아이콘은 그대로 (빈 문자열 = 지우기)
        if (request.iconKey() != null) {
            template.changeIcon(CouponIcon.fromKey(request.iconKey()));
        }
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
