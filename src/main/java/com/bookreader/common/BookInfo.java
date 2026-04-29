package com.bookreader.common;

import java.io.Serializable;

public class BookInfo implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private String id;
    private String title;
    private String author;
    private String description;
    private int totalPages;
    private String fileName;
    
    public BookInfo() {
    }
    
    public BookInfo(String id, String title, String author, int totalPages, String fileName) {
        this.id = id;
        this.title = title;
        this.author = author;
        this.totalPages = totalPages;
        this.fileName = fileName;
    }
    
    public String getId() {
        return id;
    }
    
    public void setId(String id) {
        this.id = id;
    }
    
    public String getTitle() {
        return title;
    }
    
    public void setTitle(String title) {
        this.title = title;
    }
    
    public String getAuthor() {
        return author;
    }
    
    public void setAuthor(String author) {
        this.author = author;
    }
    
    public String getDescription() {
        return description;
    }
    
    public void setDescription(String description) {
        this.description = description;
    }
    
    public int getTotalPages() {
        return totalPages;
    }
    
    public void setTotalPages(int totalPages) {
        this.totalPages = totalPages;
    }
    
    public String getFileName() {
        return fileName;
    }
    
    public void setFileName(String fileName) {
        this.fileName = fileName;
    }
    
    @Override
    public String toString() {
        return "《" + title + "》 - " + author + " (" + totalPages + "页)";
    }
}
