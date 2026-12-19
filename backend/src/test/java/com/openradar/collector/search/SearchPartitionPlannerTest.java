package com.openradar.collector.search;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SearchPartitionPlannerTest {
    @Test
    void keepsAQueryAtThe1000BoundaryAsACompleteLeaf() {
        List<SearchPartitionPlanner.StarRange> leaves =
                SearchPartitionPlanner.planStars(100, 100_000, (min, max) -> 1000L);

        assertThat(leaves).singleElement().satisfies(leaf -> {
            assertThat(leaf.min()).isEqualTo(100);
            assertThat(leaf.max()).isEqualTo(100_000);
            assertThat(leaf.complete()).isTrue();
        });
    }

    @Test
    void splitsUntilEveryMultiValueLeafIsBelowTheLimit() {
        // A bounded distribution: low Star buckets contain many old projects,
        // higher buckets contain progressively fewer projects.
        List<SearchPartitionPlanner.StarRange> leaves = SearchPartitionPlanner.planStars(100, 10_000,
                (min, max) -> (max - min + 1) * 3);

        assertThat(leaves).allSatisfy(leaf -> {
            assertThat(leaf.complete()).isTrue();
            assertThat(leaf.total()).isLessThanOrEqualTo(1000);
        });
        assertThat(leaves.get(0).min()).isEqualTo(100);
        assertThat(leaves.get(leaves.size() - 1).max()).isEqualTo(10_000);
        for (int i = 1; i < leaves.size(); i++) {
            assertThat(leaves.get(i).min()).isEqualTo(leaves.get(i - 1).max() + 1);
        }
    }

    @Test
    void marksAnUnsplitOversizedBoundaryIncompleteInsteadOfPretendingItIsComplete() {
        List<SearchPartitionPlanner.StarRange> leaves =
                SearchPartitionPlanner.planStars(42, 42, (min, max) -> 1500L);

        assertThat(leaves).singleElement().satisfies(leaf -> {
            assertThat(leaf.total()).isEqualTo(1500);
            assertThat(leaf.complete()).isFalse();
        });
    }

    @Test
    void datePartitionsCoverEveryDayExactlyOnce() {
        LocalDate start = LocalDate.of(2026, 11, 1);
        LocalDate end = LocalDate.of(2026, 11, 20);
        List<SearchPartitionPlanner.DateRange> leaves = SearchPartitionPlanner.planDates(start, end,
                range -> range.start().getDayOfMonth() < 8 ? 1200L : 400L);

        assertThat(leaves.get(0).start()).isEqualTo(start);
        assertThat(leaves.get(leaves.size() - 1).end()).isEqualTo(end);
        for (int i = 1; i < leaves.size(); i++) {
            assertThat(leaves.get(i).start()).isEqualTo(leaves.get(i - 1).end().plusDays(1));
        }
    }

    @Test
    void rejectsInvertedRanges() {
        assertThatThrownBy(() -> SearchPartitionPlanner.planStars(10, 1, (min, max) -> 0L))
                .isInstanceOf(IllegalArgumentException.class);
    }
}

