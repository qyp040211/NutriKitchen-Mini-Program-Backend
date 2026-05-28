package org.example.back.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.back.service.NotificationService;
import org.springframework.stereotype.Component;
import org.springframework.context.event.EventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationListener {

    private final NotificationService notificationService;

    @EventListener
    public void onEvent(NotificationEvent event) {
        log.info("notification event received: type={}, senderId={}, receiverId={}, bizKey={}",
                event == null ? null : event.type(),
                event == null ? null : event.senderId(),
                event == null ? null : event.receiverId(),
                event == null ? null : event.bizKey());
        notificationService.createByEvent(event);
    }
}
