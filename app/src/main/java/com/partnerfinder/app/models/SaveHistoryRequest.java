package com.partnerfinder.app.models;

/** JSON body of POST /api/history: {"query":"ani","mode":"PATTERN","resultCount":3} */
public class SaveHistoryRequest {

    private final String query;
    private final String mode;
    private final int resultCount;

    public SaveHistoryRequest(String query, String mode, int resultCount) {
        this.query = query;
        this.mode = mode;
        this.resultCount = resultCount;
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