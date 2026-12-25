package com.recallbox.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.recallbox.exception.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Pageable;

class PagingAndSpecificationsTest {

    @Test
    void defaultsAreFirstPageSize20NewestFirst() {
        Pageable p = Paging.of(null, null, null);
        assertThat(p.getPageNumber()).isZero();
        assertThat(p.getPageSize()).isEqualTo(20);
        assertThat(p.getSort().getOrderFor("createdAt").isDescending()).isTrue();
        assertThat(p.getSort().getOrderFor("id")).isNotNull();   // stable tiebreaker
    }

    @Test
    void acceptsAllowlistedSortsOnly() {
        assertThat(Paging.of(0, 10, "title,asc").getSort().getOrderFor("title").isAscending()).isTrue();
        assertThat(Paging.of(0, 10, "createdAt,desc").getSort().getOrderFor("createdAt").isDescending()).isTrue();
        assertThatThrownBy(() -> Paging.of(0, 10, "password,asc")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> Paging.of(0, 10, "title,sideways")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> Paging.of(0, 10, "title,asc,extra")).isInstanceOf(ApiException.class);
    }

    @Test
    void boundsPageAndSize() {
        assertThat(Paging.of(0, 100, null).getPageSize()).isEqualTo(100);
        assertThatThrownBy(() -> Paging.of(-1, 10, null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> Paging.of(0, 0, null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> Paging.of(0, 101, null)).isInstanceOf(ApiException.class);
    }

    @Test
    void likePatternsAreEscaped() {
        assertThat(ResourceSpecifications.escapeLike("50%_off\\")).isEqualTo("50\\%\\_off\\\\");
    }

    @Test
    void tagNamesAreCleanedAndNormalized() {
        assertThat(TagNames.clean("  ##Spring   Boot  ")).isEqualTo("Spring Boot");
        assertThat(TagNames.normalize("  #Spring   BOOT ")).isEqualTo("spring boot");
        assertThat(TagNames.clean("x".repeat(200))).hasSize(80);
    }

    @Test
    void summaryTextSplitsIntoBullets() {
        assertThat(SummaryText.bullets("- one\n- two\n\n- three")).containsExactly("one", "two", "three");
        assertThat(SummaryText.bullets(null)).isEmpty();
    }
}
