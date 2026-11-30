package com.abcorg.knowledge.assist.retrieval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class KnnRequestTest {

    @SuppressWarnings("unchecked")
    @Test
    void buildsTheKnnBodyWeExpect() {
        Map<String, Object> body = KnnRequest.build(new float[] {1f, 0f}, 5, 50);
        Map<String, Object> knn = (Map<String, Object>) body.get("knn");

        assertThat(knn).containsEntry("field", "embedding").containsEntry("k", 5).containsEntry("num_candidates", 50);
        assertThat(body).containsEntry("size", 5);
        List<String> includes = (List<String>) ((Map<String, Object>) body.get("_source")).get("includes");
        assertThat(includes).contains("content", "source_url").doesNotContain("embedding");
    }

    @Test
    void rejectsNumbersElasticsearchWouldReject() {
        assertThatThrownBy(() -> KnnRequest.build(new float[] {1f}, 10, 5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> KnnRequest.build(new float[] {1f}, 0, 5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> KnnRequest.build(new float[0], 5, 50)).isInstanceOf(IllegalArgumentException.class);
    }
}

