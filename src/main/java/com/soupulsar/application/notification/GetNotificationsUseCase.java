package com.soupulsar.application.notification;

import com.soupulsar.application.dto.response.NotificationResponse;
import com.soupulsar.application.utils.SecurityUtils;
import com.soupulsar.domain.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@RequiredArgsConstructor
public class GetNotificationsUseCase {

    private static final int DEFAULT_PAGE = 0;
    private static final int DEFAULT_SIZE = 10;
    private static final int MAX_SIZE = 100;

    private final SecurityUtils securityUtils;
    private final NotificationRepository notificationRepository;

    @Transactional(readOnly = true)
    public Page<NotificationResponse> execute(Integer page, Integer size, boolean unreadOnly) {
        UUID userId = securityUtils.getCurrentUserId();
        int pageNumber = (page != null && page >= 0) ? page : DEFAULT_PAGE;
        int pageSize = (size != null && size > 0) ? Math.min(size, MAX_SIZE) : DEFAULT_SIZE;
        Pageable pageable = PageRequest.of(pageNumber, pageSize);

        return notificationRepository.findByUserId(userId, unreadOnly, pageable);
    }
}
