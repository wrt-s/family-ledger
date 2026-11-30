package com.family.ledger.api.notification;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@AllArgsConstructor
public class NotificationVO {
    private String id;
    private String type;
    private String title;
    private String content;
    private String linkPage;
    private Boolean read;
    private LocalDateTime createdAt;
}
