package com.carbon.carbondet.event;

import com.carbon.carbondet.service.EmailService;

public record EmployeeCredentialsDispatchEvent(
        EmailService.EmployeeCredentialEmailData emailData
) {}
