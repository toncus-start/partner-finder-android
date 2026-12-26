package com.partnerfinder.app.models;

/**
 * JSON returned by GET /api/history:
 * {"id":42,"query":"ani","mode":"PATTERN","resultCount":3,"searchedAt":"2024-01-01T12:00:00"}
 */
public class SearchHistory {

    private Long id;
    private String query;
    private String mode;
    private int resultCount;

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
}