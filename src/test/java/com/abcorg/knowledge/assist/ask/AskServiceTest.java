package com.abcorg.knowledge.assist.ask;

import static com.abcorg.knowledge.assist.ask.TestChunks.chunk;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.abcorg.knowledge.assist.config.AskProperties;
import com.abcorg.knowledge.assist.config.SearchProperties;
import com.abcorg.knowledge.assist.exception.UpstreamUnavailableException;
import com.abcorg.knowledge.assist.retrieval.ChunkRetriever;
import com.abcorg.knowledge.assist.retrieval.QueryEmbedder;
import com.abcorg.knowledge.assist.retrieval.RetrievedChunk;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

class AskServiceTest {

    private static final SearchProperties SEARCH =
            new SearchProperties("http://x", "chunks", 1, 1536, "text-embedding-3-small");

    private final AtomicInteger modelCalls = new AtomicInteger();
    private final AtomicReference<Prompt> seenPrompt = new AtomicReference<>();
    private final QueryEmbedder embedder = mock(QueryEmbedder.class);
    private final ChunkRetriever retriever = mock(ChunkRetriever.class);

    private AskService service(int maxContextTokens) {
        ChatModel fakeModel = prompt -> {           // VERIFY 3 in section 5 if this does not compile
            modelCalls.incrementAndGet();
            seenPrompt.set(prompt);
            return new ChatResponse(List.of(new Generation(new AssistantMessage("  Set it with server.port [1].  "))));
        };
        when(embedder.embed(anyString()))
                .thenReturn(new QueryEmbedder.QueryEmbedding(new float[] {1f}, 4, "text-embedding-3-small"));
        AskProperties props = new AskProperties(5, 50, maxContextTokens, 300, Duration.ofSeconds(5));
        return new AskService(embedder, retriever, ChatClient.builder(fakeModel), props, SEARCH, "fake-chat-model");
    }

    private void retrieverReturns(List<RetrievedChunk> chunks) {
        when(retriever.search(any(float[].class), anyInt())).thenReturn(chunks);
    }

    @Test
    void braceCharactersInDocumentsReachTheModelUnchanged() {
        String code = "server:\n  port: ${PORT:8080}\nmap: {a: 1}\n{{ not a template }}";
        retrieverReturns(List.of(chunk("c1", code, 0.83)));

        AskResponse response = service(3000).ask("How do I set the port?");

        assertThat(response.answer()).isEqualTo("Set it with server.port [1].");     // trimmed
        String sent = seenPrompt.get().getUserMessage().getText();
        assertThat(sent).contains("${PORT:8080}", "{{ not a template }}", "map: {a: 1}");
        assertThat(modelCalls).hasValue(1);
    }

    @Test
    void nothingRetrievedMeansTheRefusalAndNoModelCall() {
        retrieverReturns(List.of());

        AskResponse response = service(3000).ask("anything");

        assertThat(response.answer()).isEqualTo(PromptFactory.REFUSAL);
        assertThat(response.sources()).isEmpty();
        assertThat(response.usage()).isEqualTo(AskResponse.Usage.NONE);
        assertThat(modelCalls).hasValue(0);
    }

    @Test
    void sourcesAreExactlyTheChunksThatFitTheBudget() {
        String filler = "word ".repeat(80);
        retrieverReturns(List.of(chunk("c1", filler, 0.9), chunk("c2", filler, 0.8), chunk("c3", filler, 0.7)));

        AskResponse response = service(250).ask("q");

        assertThat(response.sources()).extracting(AskResponse.Source::chunkId).containsExactly("c1", "c2");
        assertThat(response.sources()).extracting(AskResponse.Source::rank).containsExactly(1, 2);
    }

    @Test
    void aFailingModelBecomesUpstreamUnavailable() {
        retrieverReturns(List.of(chunk("c1", "x", 0.5)));
        when(embedder.embed(anyString()))
                .thenReturn(new QueryEmbedder.QueryEmbedding(new float[] {1f}, 1, "text-embedding-3-small"));
        ChatModel broken = prompt -> {
            throw new IllegalStateException("provider down");
        };
        AskService service = new AskService(embedder, retriever, ChatClient.builder(broken),
                new AskProperties(5, 50, 3000, 300, Duration.ofSeconds(5)), SEARCH, "m");

        assertThatThrownBy(() -> service.ask("q"))
                .isInstanceOf(UpstreamUnavailableException.class)
                .hasCauseInstanceOf(IllegalStateException.class);
    }
}

