package com.abcorg.knowledge.assist.ask;

import static com.abcorg.knowledge.assist.ask.TestChunks.chunk;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AskResponseTest {

    @Test
    void shortTextIsKeptAndWhitespaceCollapsed() {
        assertThat(AskResponse.Source.of(1, chunk("s", "a\n\n  b", 0.5), 100).snippet()).isEqualTo("a b");
    }

    @Test
    void longTextIsCutOnAWordBoundaryWithAnEllipsis() {
        String longText = "Alpha beta gamma. ".repeat(40);

        String snippet = AskResponse.Source.of(1, chunk("s", longText, 0.5), 100).snippet();

        String kept = snippet.substring(0, snippet.length() - 1);
        assertThat(snippet).endsWith("…").hasSizeLessThanOrEqualTo(101);
        assertThat(longText).startsWith(kept);
        assertThat(longText.charAt(kept.length())).isEqualTo(' ');
    }

    @Test
    void sourceKeepsRankAndScore() {
        AskResponse.Source s = AskResponse.Source.of(3, chunk("s", "x", 0.77), 100);

        assertThat(s.rank()).isEqualTo(3);
        assertThat(s.score()).isEqualTo(0.77);
    }
}

