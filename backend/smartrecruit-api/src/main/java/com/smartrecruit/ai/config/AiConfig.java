package com.smartrecruit.ai.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AiConfig {

    /** Client de chat partagé (Spring AI). Le system prompt est fourni à chaque requête. */
    @Bean
    ChatClient aiChatClient(ChatClient.Builder builder) {
        return builder.build();
    }
}
