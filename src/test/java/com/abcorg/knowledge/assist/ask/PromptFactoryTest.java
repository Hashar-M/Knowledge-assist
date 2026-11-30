package com.abcorg.knowledge.assist.ask;

import static com.abcorg.knowledge.assist.ask.TestChunks.chunk;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class PromptFactoryTest {

    @Test
    void systemPromptContainsTheExactRefusalSentence() {
        assertThat(PromptFactory.system()).contains(PromptFactory.REFUSAL);
    }

    @Test
    void bracesDollarsAndPercentSignsInDocumentsAreUntouched() {
        String code = "server:\n  port: ${PORT:8080}\nmap: {a: 1}\n{{ not a template }}\n100% done %s %d";
        String context = ContextBuilder.build(List.of(chunk("b", code, 0.5)), 3000).text();

        String user = PromptFactory.user("What is the port?", context);

        assertThat(user).contains("${PORT:8080}", "{{ not a template }}", "map: {a: 1}", "100% done %s %d");
        assertThat(user).startsWith("<context>\n[1] ").endsWith("\n</context>\n\nQuestion: What is the port?");
    }
}

