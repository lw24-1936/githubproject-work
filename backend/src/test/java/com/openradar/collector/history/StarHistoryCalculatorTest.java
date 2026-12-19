package com.openradar.collector.history;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StarHistoryCalculatorTest {
    @Test
    void sumsOnlyTheInclusiveSevenDayWindowWhenCoverageIsComplete() {
        LocalDate today = LocalDate.of(2026, 12, 19);
        List<StarHistoryCalculator.DailyStar> rows = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            rows.add(new StarHistoryCalculator.DailyStar(today.minusDays(9L - i), i + 1, "COMPLETE"));
        }

        StarHistoryCalculator.GrowthResult result =
                StarHistoryCalculator.windowGrowth(rows, today, 7);

        assertThat(result.start()).isEqualTo(today.minusDays(6));
        assertThat(result.value()).isEqualTo(4 + 5 + 6 + 7 + 8 + 9 + 10);
        assertThat(result.coverage()).isEqualTo("COMPLETE");
    }

    @Test
    void missingDateIsPartialAndIsNeverBackfilledAsZero() {
        LocalDate today = LocalDate.of(2026, 12, 19);
        List<StarHistoryCalculator.DailyStar> rows = List.of(
                new StarHistoryCalculator.DailyStar(today.minusDays(2), 5, "COMPLETE"),
                new StarHistoryCalculator.DailyStar(today.minusDays(1), 7, "COMPLETE"),
                new StarHistoryCalculator.DailyStar(today, 9, "COMPLETE")
        );

        StarHistoryCalculator.GrowthResult result =
                StarHistoryCalculator.windowGrowth(rows, today, 7);

        assertThat(result.coverage()).isEqualTo("PARTIAL");
        assertThat(result.coveredDays()).isEqualTo(3);
        assertThat(result.value()).isEqualTo(21);
    }

    @Test
    void abnormalCoverageExcludesThatDayFromCompleteRanking() {
        LocalDate today = LocalDate.of(2026, 12, 19);
        List<StarHistoryCalculator.DailyStar> rows = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            rows.add(new StarHistoryCalculator.DailyStar(today.minusDays(6L - i), 3,
                    i == 3 ? "ABNORMAL" : "COMPLETE"));
        }

        StarHistoryCalculator.GrowthResult result =
                StarHistoryCalculator.windowGrowth(rows, today, 7);

        assertThat(result.coverage()).isEqualTo("PARTIAL");
        assertThat(result.coveredDays()).isEqualTo(6);
    }
}
