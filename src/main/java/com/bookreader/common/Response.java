package com.bookreader.common;

import java.io.Serializable;
import java.util.List;

public class Response implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private MessageType type;
    private boolean success;
    private String message;
    private List<BookInfo> bookList;
    private BookInfo bookInfo;
    private PageContent pageContent;
    private int progress;
    private int queuePosition;
    private int totalQueue;
    
    public Response() {
    }
    
    public Response(MessageType type) {
        this.type = type;
    }
    
    public MessageType getType() {
        return type;
    }
    
    public void setType(MessageType type) {
        this.type = type;
    }
    
    public boolean isSuccess() {
        return success;
    }
    
    public void setSuccess(boolean success) {
        this.success = success;
    }
    
    public String getMessage() {
        return message;
    }
    
    public void setMessage(String message) {
        this.message = message;
    }
    
    public List<BookInfo> getBookList() {
        return bookList;
    }
    
    public void setBookList(List<BookInfo> bookList) {
        this.bookList = bookList;
    }
    
    public BookInfo getBookInfo() {
        return bookInfo;
    }
    
    public void setBookInfo(BookInfo bookInfo) {
        this.bookInfo = bookInfo;
    }
    
    public PageContent getPageContent() {
        return pageContent;
    }
    
    public void setPageContent(PageContent pageContent) {
        this.pageContent = pageContent;
    }
    
    public int getProgress() {
        return progress;
    }
    
    public void setProgress(int progress) {
        this.progress = progress;
    }
    
    public int getQueuePosition() {
        return queuePosition;
    }
    
    public void setQueuePosition(int queuePosition) {
        this.queuePosition = queuePosition;
    }
    
    public int getTotalQueue() {
        return totalQueue;
    }
    
    public void setTotalQueue(int totalQueue) {
        this.totalQueue = totalQueue;
    }
}
