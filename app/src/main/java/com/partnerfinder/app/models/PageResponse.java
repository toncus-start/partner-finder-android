package com.partnerfinder.app.models;

import java.util.List;

/**
 * Mirrors the backend PageResponse<T>.
 * Example: {"content":[...],"page":0,"size":20,"totalElements":42,"totalPages":3,"hasNext":true}
 */
public class PageResponse<T> {

    private List<T> content;
    private int page;
    private int size;
    private long totalElements;
    private int totalPages;
    private boolean hasNext;

    public List<T> getContent() { return content; }
    public int getPage() { return page; }
    public int getSize() { return size; }
    public long getTotalElements() { return totalElements; }
    public int getTotalPages() { return totalPages; }
    public boolean isHasNext() { return hasNext; }
}