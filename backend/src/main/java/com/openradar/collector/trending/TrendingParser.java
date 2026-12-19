package com.openradar.collector.trending;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class TrendingParser {
    static final String REPO_ARTICLE = "article.Box-row";
    static final String REPO_LINK = "h2 a";
    static final String DESCRIPTION = "p";
    static final String LANGUAGE = "[itemprop=programmingLanguage]";
    static final String TOTAL_STARS = "a[href$='/stargazers']";
    static final String PERIOD_TEXT = "span.d-inline-block.float-sm-right";
    private static final Pattern NUMERIC = Pattern.compile("([\\d,]+(?:\\.\\d+)?)\\s*([kKmM]?)");
    private static final Pattern WEEKLY = Pattern.compile("([\\d,]+(?:\\.\\d+)?)\\s*([kKmM]?)\\s+stars\\s+this\\s+week",
            Pattern.CASE_INSENSITIVE);

    public List<TrendingItem> parse(String html) {
        Document document = Jsoup.parse(html == null ? "" : html, "https://github.com/");
        Elements articles = document.select(REPO_ARTICLE);
        if (articles.isEmpty()) {
            throw new TrendingParseException("NO_ARTICLES",
                    "Trending page contained no repository rows; selectors or page structure may have changed");
        }
        List<TrendingItem> result = new ArrayList<>();
        int rank = 1;
        for (Element article : articles) {
            Element link = article.selectFirst(REPO_LINK);
            if (link == null || link.attr("href").isBlank()) {
                result.add(new TrendingItem(rank++, null, null, null, null, null, null,
                        "FAILED", "Repository link missing"));
                continue;
            }
            String fullName = link.attr("href").replaceFirst("^/", "").replaceAll("/+$", "");
            if (!fullName.matches("[^/]+/[^/]+")) {
                result.add(new TrendingItem(rank++, fullName, null, null, null, null, null,
                        "FAILED", "Invalid repository link"));
                continue;
            }
            Element description = article.selectFirst(DESCRIPTION);
            Element language = article.selectFirst(LANGUAGE);
            Element total = article.selectFirst(TOTAL_STARS);
            Element period = article.selectFirst(PERIOD_TEXT);
            String periodText = period == null ? null : period.text().trim();
            Long weekly = parseWeekly(periodText);
            Long totalStars = total == null ? null : parseCount(total.text());
            String status = weekly == null && periodText != null && !periodText.isBlank() ? "PARTIAL" : "SUCCESS";
            String message = weekly == null ? "Weekly Star increment was not present; item is not rankable" : null;
            result.add(new TrendingItem(rank++, fullName,
                    description == null ? null : description.text().trim(),
                    language == null ? null : language.text().trim(),
                    totalStars, weekly, periodText, status, message));
        }
        return List.copyOf(result);
    }

    public static Long parseWeekly(String text) {
        if (text == null) return null;
        Matcher matcher = WEEKLY.matcher(text);
        if (!matcher.find()) return null;
        return parseNumeric(matcher.group(1), matcher.group(2));
    }

    public static Long parseCount(String text) {
        if (text == null) return null;
        Matcher matcher = NUMERIC.matcher(text.replace("\u00a0", " "));
        if (!matcher.find()) return null;
        return parseNumeric(matcher.group(1), matcher.group(2));
    }

    private static Long parseNumeric(String number, String suffix) {
        try {
            double value = Double.parseDouble(number.replace(",", ""));
            return switch (suffix.toLowerCase(Locale.ROOT)) {
                case "k" -> Math.round(value * 1_000);
                case "m" -> Math.round(value * 1_000_000);
                default -> Math.round(value);
            };
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public static class TrendingParseException extends RuntimeException {
        private final String code;

        public TrendingParseException(String code, String message) {
            super(message);
            this.code = code;
        }

        public String getCode() {
            return code;
        }
    }
}

