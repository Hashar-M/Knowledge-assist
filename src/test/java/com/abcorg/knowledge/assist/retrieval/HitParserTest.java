package com.abcorg.knowledge.assist.retrieval;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class HitParserTest {

    private static Map<String, Object> hit(String id, double score, String title) {
        Map<String, Object> source = Map.of(
                "doc_id", "spring-boot:actuator/endpoints.adoc", "product", "spring-boot", "title", title,
                "heading_path", "Endpoints > Exposing", "source_url", "https://example.invalid/e",
                "license", "Apache-2.0", "content", "Endpoints > Exposing\n\nSet management.endpoints.web.exposure.include.");
        return Map.of("_id", id, "_score", score, "_source", source);
    }

    @Test
    void keepsOrderFieldsAndScore() {
        Map<String, Object> response = Map.of("hits", Map.of("hits",
                List.of(hit("spring-boot:actuator/endpoints.adoc#3", 0.87, "Endpoints"), hit("kafka:design#1", 0.61, "Other"))));

        List<RetrievedChunk> chunks = HitParser.parse(response);

        assertThat(chunks).extracting(RetrievedChunk::chunkId)
                .containsExactly("spring-boot:actuator/endpoints.adoc#3", "kafka:design#1");
        assertThat(chunks.get(0).score()).isEqualTo(0.87);
        assertThat(chunks.get(0).license()).isEqualTo("Apache-2.0");
        assertThat(chunks.get(0).headingPath()).isEqualTo("Endpoints > Exposing");
    }

    @Test
    void emptyOrUnexpectedResponsesGiveNoChunks() {
        assertThat(HitParser.parse(null)).isEmpty();
        assertThat(HitParser.parse(Map.of())).isEmpty();
        assertThat(HitParser.parse(Map.of("hits", Map.of("hits", List.of())))).isEmpty();
        assertThat(HitParser.parse(Map.of("hits", Map.of("hits", List.of(Map.of("_id", "x", "_score", 1.0)))))).isEmpty();
    }
}

