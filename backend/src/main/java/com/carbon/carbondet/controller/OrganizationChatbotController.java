package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.ChatbotMessageRequest;
import com.carbon.carbondet.dto.ChatbotMessageResponse;
import com.carbon.carbondet.dto.ChatbotStatusResponse;
import com.carbon.carbondet.service.OrganizationChatbotService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/org/chatbot")
@PreAuthorize("hasRole('ORGANIZATION')")
public class OrganizationChatbotController {

    private final OrganizationChatbotService organizationChatbotService;

    public OrganizationChatbotController(OrganizationChatbotService organizationChatbotService) {
        this.organizationChatbotService = organizationChatbotService;
    }

    @GetMapping("/status")
    public ChatbotStatusResponse status(Authentication authentication) {
        return organizationChatbotService.getStatus(authentication.getName());
    }

    @PostMapping("/message")
    public ResponseEntity<ChatbotMessageResponse> sendMessage(
            Authentication authentication,
            @Valid @RequestBody ChatbotMessageRequest request) {
        return organizationChatbotService.processMessage(authentication.getName(), request);
    }
}
