package ai.caramel.support.config;

import ai.caramel.support.chat.NativeThoughtClassifier;
import ai.caramel.support.chat.ReplyPartClassifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Chooses how thinking is told apart from the answer (feature 003, research R-8). */
@Configuration(proxyBeanMethods = false)
class ReplyClassifierConfig {

    @Bean
    ReplyPartClassifier replyPartClassifier(SupportProperties props) {
        return switch (props.reply().thinking().mode()) {
            case NATIVE -> new NativeThoughtClassifier();
            case TAGS -> throw new IllegalStateException(
                    "support.reply.thinking.mode=tags is not implemented. Use native.");
        };
    }
}
