package com.recallbox.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.recallbox.repository.ChunkEmbeddingRepository.SearchHit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AssistantServiceTest {

    @Test
    void parsesSingleMultipleAndCommaSeparatedCitations() {
        assertThat(AssistantService.citedNumbers("Spring uses DI [1].", 3)).containsExactly(1);
        assertThat(AssistantService.citedNumbers("Both agree [2][3] and also [1, 3].", 3)).containsExactly(1, 2, 3);
    }

    @Test
    void ignoresCitationsToExcerptsThatWereNeverProvided() {
        assertThat(AssistantService.citedNumbers("Invented [7] and [0] and [99].", 3)).isEmpty();
        assertThat(AssistantService.citedNumbers("Array access a[1] looks like a citation but 5 is out of range [5]", 2)).containsExactly(1);
        assertThat(AssistantService.citedNumbers("No citations here.", 3)).isEqualTo(Set.of());
    }

    @Test
    void sourcesBlockNumbersExcerptsInOrderWithTitleAndUrl() {
        List<SearchHit> hits = List.of(
                new SearchHit(UUID.randomUUID(), UUID.randomUUID(), "JWT Guide", "https://example.com/jwt", "JWT is a token format.", 0.9),
                new SearchHit(UUID.randomUUID(), UUID.randomUUID(), "My note", null, "Remember to rotate keys.", 0.8));
        String block = AssistantService.sourcesBlock(hits);
        assertThat(block).startsWith("<sources>").endsWith("</sources>");
        assertThat(block).contains("[1] JWT Guide (https://example.com/jwt)\nJWT is a token format.");
        assertThat(block).contains("[2] My note\nRemember to rotate keys.");
        assertThat(block.indexOf("[1]")).isLessThan(block.indexOf("[2]"));
    }
}
