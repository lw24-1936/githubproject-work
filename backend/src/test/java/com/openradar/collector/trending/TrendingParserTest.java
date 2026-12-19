package com.openradar.collector.trending;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TrendingParserTest {
    private final TrendingParser parser = new TrendingParser();

    @Test
    void parsesWeeklyIncrementAndCommaSeparatedStarTotal() {
        String html = """
                <article class="Box-row">
                  <h2><a href="/acme/radar">acme / radar</a></h2>
                  <p>A focused discovery tool.</p>
                  <span itemprop="programmingLanguage">TypeScript</span>
                  <a href="/acme/radar/stargazers">12,345</a>
                  <span class="d-inline-block float-sm-right">1.2k stars this week</span>
                </article>
                """;

        List<TrendingItem> items = parser.parse(html);

        assertThat(items).singleElement().satisfies(item -> {
            assertThat(item.fullName()).isEqualTo("acme/radar");
            assertThat(item.description()).isEqualTo("A focused discovery tool.");
            assertThat(item.language()).isEqualTo("TypeScript");
            assertThat(item.totalStars()).isEqualTo(12_345);
            assertThat(item.periodStars()).isEqualTo(1_200);
            assertThat(item.parseStatus()).isEqualTo("SUCCESS");
        });
    }

    @Test
    void neverUsesTotalStarsWhenWeeklyIncrementIsMissing() {
        String html = """
                <article class="Box-row">
                  <h2><a href="/acme/radar">acme / radar</a></h2>
                  <a href="/acme/radar/stargazers">99,000</a>
                  <span class="d-inline-block float-sm-right">737 stars today</span>
                </article>
                """;

        TrendingItem item = parser.parse(html).get(0);

        assertThat(item.totalStars()).isEqualTo(99_000);
        assertThat(item.periodStars()).isNull();
        assertThat(item.periodText()).contains("stars today");
        assertThat(item.parseStatus()).isEqualTo("PARTIAL");
        assertThat(item.parseMessage()).contains("not rankable");
    }

    @Test
    void treatsMissingRepositoryRowsAsAParserFailure() {
        assertThatThrownBy(() -> parser.parse("<html><body><main>changed</main></body></html>"))
                .isInstanceOfSatisfying(TrendingParser.TrendingParseException.class,
                        ex -> assertThat(ex.getCode()).isEqualTo("NO_ARTICLES"));
    }

    @Test
    void weeklyTextMustExplicitlySayThisWeek() {
        assertThat(TrendingParser.parseWeekly("47,053 stars this week")).isEqualTo(47_053);
        assertThat(TrendingParser.parseWeekly("737 stars today")).isNull();
        assertThat(TrendingParser.parseWeekly("47,053 total stars")).isNull();
    }
}

