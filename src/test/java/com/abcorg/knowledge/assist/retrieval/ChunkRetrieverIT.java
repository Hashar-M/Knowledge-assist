package com.abcorg.knowledge.assist.retrieval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.abcorg.knowledge.assist.config.AskProperties;
import com.abcorg.knowledge.assist.config.SearchProperties;
import com.abcorg.knowledge.assist.runner.ChunkIndexInitializer;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.testcontainers.elasticsearch.ElasticsearchContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.json.JsonMapper;

@Testcontainers
class ChunkRetrieverIT {

    // Use the same pinned 9.x tag as docker-compose.yml.
    @Container
    static ElasticsearchContainer es =
            new ElasticsearchContainer("docker.elastic.co/elasticsearch/elasticsearch:9.0.0")
                    .withEnv("xpack.security.enabled", "false");

    private final JsonMapper json = JsonMapper.builder().build();

    private SearchProperties search() {
        return new SearchProperties("http://" + es.getHttpHostAddress(), "chunks", 1, 1536, "text-embedding-3-small");
    }

    private RestClient http() {
        return RestClient.builder().baseUrl("http://" + es.getHttpHostAddress()).build();
    }

    private ChunkRetriever retriever() {
        return new ChunkRetriever(RestClient.builder(), search(),
                new AskProperties(5, 50, 3000, 300, Duration.ofSeconds(5)), json);
    }

    @BeforeEach
    void freshIndex() throws Exception {
        try {
            http().delete().uri("/chunks_v1").retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.NotFound ignored) {
            // nothing to delete
        }
        new ChunkIndexInitializer(RestClient.builder(), search()).ensureIndex();
    }

    private static float[] axis(int i) {
        float[] v = new float[1536];
        v[i] = 1f;                                   // never a zero vector: cosine is undefined for it
        return v;
    }

    private void index(String id, String product, int axis) {
        Map<String, Object> doc = new LinkedHashMap<>();
        doc.put("doc_id", product + ":test.adoc");
        doc.put("product", product);
        doc.put("source_url", "https://example.invalid/" + product);
        doc.put("source_commit", "abc");
        doc.put("license", "Apache-2.0");
        doc.put("title", "Title " + product);
        doc.put("heading_path", "Title > Section");
        doc.put("chunk_index", 0);
        doc.put("token_count", 5);
        doc.put("content", "content of " + product);
        doc.put("embedding", axis(axis));
        http().put().uri("/chunks/_doc/{id}?refresh=true", id)
                .contentType(MediaType.APPLICATION_JSON)
                .body(json.writeValueAsString(doc))
                .retrieve().toBodilessEntity();
    }

    @Test
    void nearestVectorComesFirstAndScoresFollowTheCosineFormula() {
        index("a", "spring-boot", 0);
        index("b", "kafka", 1);
        index("c", "kubernetes", 2);

        List<RetrievedChunk> hits = retriever().search(axis(1), 3);

        assertThat(hits).hasSize(3);
        assertThat(hits.get(0).chunkId()).isEqualTo("b");
        assertThat(hits.get(0).product()).isEqualTo("kafka");
        assertThat(hits.get(0).content()).isEqualTo("content of kafka");
        assertThat(hits.get(0).score()).isCloseTo(1.0, within(0.02));     // cosine 1: (1 + 1) / 2
        assertThat(hits.get(1).score()).isCloseTo(0.5, within(0.02));     // cosine 0: (1 + 0) / 2
    }

    @Test
    void kLimitsTheNumberOfHits() {
        index("a", "spring-boot", 0);
        index("b", "kafka", 1);

        assertThat(retriever().search(axis(0), 1)).hasSize(1);
    }
}

