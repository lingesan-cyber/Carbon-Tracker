package com.carbon.carbondet.event;

import com.carbon.carbondet.service.EmailService;

public record SupportTicketInProgressEvent(EmailService.SupportTicketInProgressEmailData emailData) {
}
