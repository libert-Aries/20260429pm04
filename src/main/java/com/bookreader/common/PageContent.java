package com.bookreader.common;

import java.io.Serializable;

public class PageContent implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private String bookId;
    private int pageNumber;
    private int totalPages;
    private String content;
    private boolean hasPrevious;
    private boolean hasNext;
    
    public PageContent() {
    }
    
    public PageContent(String bookId, int pageNumber, int totalPages, String content) {
        this.bookId = bookId;
        this.pageNumber = pageNumber;
        this.totalPages = totalPages;
        this.content = content;
        this.hasPrevious = pageNumber > 1;
        this.hasNext = pageNumber < totalPages;
    }
    
    public String getBookId() {
        return bookId;
    }
    
    public void setBookId(String bookId) {
        this.bookId = bookId;
    }
    
    public int getPageNumber() {
        return pageNumber;
    }
    
    public void setPageNumber(int pageNumber) {
        this.pageNumber = pageNumber;
        this.hasPrevious = pageNumber > 1;
    }
    
    public int getTotalPages() {
        return totalPages;
    }
    
    public void setTotalPages(int totalPages) {
        this.totalPages = totalPages;
        this.hasNext = pageNumber < totalPages;
    }
    
    public String getContent() {
        return content;
    }
    
    public void setContent(String content) {
        this.content = content;
    }
    
    public boolean isHasPrevious() {
        return hasPrevious;
    }
    
    public void setHasPrevious(boolean hasPrevious) {
        this.hasPrevious = hasPrevious;
    }
    
    public boolean isHasNext() {
        return hasNext;
    }
    
    public void setHasNext(boolean hasNext) {
        this.hasNext = hasNext;
    }
}
