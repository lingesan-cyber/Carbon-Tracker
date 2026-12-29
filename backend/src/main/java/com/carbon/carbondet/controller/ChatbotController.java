package com.carbon.carbondet.controller;

import com.carbon.carbondet.dto.ChatbotMessageRequest;
import com.carbon.carbondet.dto.ChatbotMessageResponse;
import com.carbon.carbondet.dto.ChatbotStatusResponse;
import com.carbon.carbondet.service.ChatbotService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/user/chatbot")
@PreAuthorize("hasRole('USER')")
public class ChatbotController {

    private final ChatbotService chatbotService;

    public ChatbotController(ChatbotService chatbotService) {
        this.chatbotService = chatbotService;
    }

    @GetMapping("/status")
    public ChatbotStatusResponse status(Authentication authentication) {
        return chatbotService.getStatus(authentication.getName());
    }

    @PostMapping("/message")
    public ResponseEntity<ChatbotMessageResponse> sendMessage(
            Authentication authentication,
            @Valid @RequestBody ChatbotMessageRequest request) {
        return chatbotService.processMessage(authentication.getName(), request);
    }
}
