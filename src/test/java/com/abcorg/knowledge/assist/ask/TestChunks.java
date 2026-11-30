package com.abcorg.knowledge.assist.ask;

import com.abcorg.knowledge.assist.retrieval.RetrievedChunk;

final class TestChunks {

    private TestChunks() {
    }

    static RetrievedChunk chunk(String id, String content, double score) {
        return new RetrievedChunk(id, "spring-boot:a.adoc", "spring-boot", "Actuator", "Actuator > Endpoints",
                "https://example.invalid/a", "Apache-2.0", content, score);
    }
}

