package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.ChatbotMessageRequest;
import com.carbon.carbondet.dto.ChatbotMessageResponse;
import com.carbon.carbondet.dto.ChatbotStatusResponse;
import com.carbon.carbondet.service.AdminChatbotService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/chatbot")
@PreAuthorize("hasRole('ADMIN')")
public class AdminChatbotController {

    private final AdminChatbotService adminChatbotService;

    public AdminChatbotController(AdminChatbotService adminChatbotService) {
        this.adminChatbotService = adminChatbotService;
    }

    @GetMapping("/status")
    public ChatbotStatusResponse status(Authentication authentication) {
        return adminChatbotService.getStatus(authentication.getName());
    }

    @PostMapping("/message")
    public ResponseEntity<ChatbotMessageResponse> sendMessage(
            Authentication authentication,
            @Valid @RequestBody ChatbotMessageRequest request) {
        return adminChatbotService.processMessage(authentication.getName(), request);
    }
}
