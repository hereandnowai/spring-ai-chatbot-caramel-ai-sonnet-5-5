package ai.caramel.support.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

/**
 * The single support {@link ChatClient}: persona and guardrails from the system prompt file.
 * Conversation memory is not wired here: {@code ChatService} reads and writes it, so that only
 * answer text is ever remembered (feature 003, research R-3). Persona changes belong in
 * {@code prompts/support-system.st}, never in the UI (Constitution III).
 */
@Configuration(proxyBeanMethods = false)
class ChatClientConfig {

    @Bean
    ChatClient supportChatClient(
            ChatClient.Builder builder,
            @Value("classpath:prompts/support-system.st") Resource systemPrompt) {
        return builder
                .defaultSystem(systemPrompt)
                .build();
    }
}
