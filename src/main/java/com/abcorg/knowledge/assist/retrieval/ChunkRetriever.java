package com.abcorg.knowledge.assist.retrieval;

import com.abcorg.knowledge.assist.config.AskProperties;
import com.abcorg.knowledge.assist.config.SearchProperties;
import com.abcorg.knowledge.assist.exception.UpstreamUnavailableException;
import java.net.http.HttpClient;
import java.util.List;
import java.util.Map;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

/** Approximate kNN search over the "chunks" alias, with Spring's RestClient as in Chapters 5 and 8. */
@Component
public class ChunkRetriever {

    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE = new ParameterizedTypeReference<>() { };

    private final RestClient es;
    private final SearchProperties search;
    private final AskProperties props;
    private final JsonMapper json;

    public ChunkRetriever(RestClient.Builder builder, SearchProperties search, AskProperties props, JsonMapper json) {
        // HTTP/1.1 explicitly: the JDK client otherwise tries an h2c upgrade on plain http, which is needless risk here.
        HttpClient http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(props.searchTimeout())
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(props.searchTimeout());

        this.es = builder.baseUrl(search.baseUrl()).requestFactory(factory).build();
        this.search = search;
        this.props = props;
        this.json = json;
    }

    public List<RetrievedChunk> search(float[] queryVector) {
        return search(queryVector, props.topK());
    }

    /** The k nearest chunks, best first. Chapter 10 calls this with several values of k. */
    public List<RetrievedChunk> search(float[] queryVector, int k) {
        int numCandidates = Math.max(props.numCandidates(), k);
        String body = json.writeValueAsString(KnnRequest.build(queryVector, k, numCandidates));
        Map<String, Object> response;
        try {
            response = es.post()
                    .uri("/{alias}/_search", search.alias())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(MAP_TYPE);
        } catch (ResourceAccessException | HttpServerErrorException | HttpClientErrorException.TooManyRequests e) {
            throw new UpstreamUnavailableException("Elasticsearch search failed", e);   // timeouts, 5xx, 429
        }                                                                              // a 400 is our bug: let it surface as 500
        return HitParser.parse(response);
    }
}
