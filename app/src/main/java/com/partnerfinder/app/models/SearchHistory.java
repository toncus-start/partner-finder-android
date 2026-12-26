package com.partnerfinder.app.models;

/**
 * JSON returned by GET /api/history:
 * {"id":42,"query":"ani","mode":"PATTERN","resultCount":3,"searchedAt":"2024-01-01T12:00:00"}
 *
 * {@code searchedAt} is an ISO-8601 LocalDateTime string (kept as String on
 * the client, like Partner.nextBillingDate) and is shown as relative time.
 */
public class SearchHistory {

    private Long id;
    private String query;
    private String mode;
    private int resultCount;
    private String searchedAt;

    public Long getId() {
        return id;
    }

    public String getQuery() {
        return query;
    }

    public String getMode() {
        return mode;
    }

    public int getResultCount() {
        return resultCount;
    }

    public String getSearchedAt() {
        return searchedAt;
    }
}