package com.carbon.carbondet.event;

import com.carbon.carbondet.service.EmailService;

public record SupportTicketAdminReplyEvent(EmailService.SupportTicketAdminReplyEmailData emailData) {
}
