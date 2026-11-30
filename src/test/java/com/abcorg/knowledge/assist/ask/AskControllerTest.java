package com.abcorg.knowledge.assist.ask;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.abcorg.knowledge.assist.exception.UpstreamUnavailableException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AskController.class)
class AskControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    AskService service;

    private static String json(String question) {
        return "{\"question\":\"" + question + "\"}";
    }

    @Test
    void blankQuestionIsRejectedWithoutCallingTheService() throws Exception {
        mvc.perform(post("/ask").contentType(MediaType.APPLICATION_JSON).content(json("   ")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void overlongQuestionIsRejected() throws Exception {
        mvc.perform(post("/ask").contentType(MediaType.APPLICATION_JSON).content(json("x".repeat(1001))))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void happyPathReturnsAnswerSourcesAndUsage() throws Exception {
        var source = new AskResponse.Source(1, "spring-boot:a.adoc#0", "spring-boot", "Actuator", "Actuator > Endpoints",
                "https://example.invalid/a", "Apache-2.0", 0.81, "snippet");
        when(service.ask("How?")).thenReturn(new AskResponse("Do it [1].", List.of(source),
                new AskResponse.Usage(900, 40, 940), new AskResponse.Timings(100, 8, 1500, 1620),
                new AskResponse.Models("chat", "embed")));

        mvc.perform(post("/ask").contentType(MediaType.APPLICATION_JSON).content(json("How?")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("Do it [1]."))
                .andExpect(jsonPath("$.sources[0].rank").value(1))
                .andExpect(jsonPath("$.sources[0].license").value("Apache-2.0"))
                .andExpect(jsonPath("$.usage.totalTokens").value(940));
    }

    @Test
    void aFailingDependencyIsA503ProblemWithAGenericMessage() throws Exception {
        when(service.ask(anyString())).thenThrow(new UpstreamUnavailableException("secret provider detail", null));

        mvc.perform(post("/ask").contentType(MediaType.APPLICATION_JSON).content(json("q")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("A dependency (search or the model provider) is unavailable. Try again shortly."));
    }
}

