package com.bookreader.client;

import com.bookreader.common.*;

import java.io.*;
import java.net.Socket;
import java.util.List;

public class BookClient {
    private final String serverHost;
    private final int serverPort;
    private Socket socket;
    private ObjectOutputStream output;
    private ObjectInputStream input;
    private boolean connected;
    private String currentUser;
    private String currentBookId;
    private int currentPage;
    private BookInfo currentBook;
    private List<BookInfo> bookList;
    
    public BookClient(String serverHost, int serverPort) {
        this.serverHost = serverHost;
        this.serverPort = serverPort;
        this.connected = false;
    }
    
    public boolean connect() {
        try {
            socket = new Socket(serverHost, serverPort);
            output = new ObjectOutputStream(socket.getOutputStream());
            input = new ObjectInputStream(socket.getInputStream());
            connected = true;
            System.out.println("已连接到服务器: " + serverHost + ":" + serverPort);
            return true;
        } catch (IOException e) {
            System.err.println("连接服务器失败: " + e.getMessage());
            return false;
        }
    }
    
    public void disconnect() {
        try {
            if (connected) {
                if (currentBookId != null && currentPage > 0) {
                    saveProgress(currentBookId, currentPage);
                }
                
                Request logoutRequest = new Request(MessageType.LOGOUT);
                sendRequest(logoutRequest);
            }
        } catch (Exception e) {
            // ignore
        } finally {
            try {
                if (input != null) input.close();
                if (output != null) output.close();
                if (socket != null && !socket.isClosed()) socket.close();
            } catch (IOException e) {
                // ignore
            }
            connected = false;
            currentUser = null;
            System.out.println("已断开连接");
        }
    }
    
    private Response sendRequest(Request request) {
        if (!connected) {
            System.err.println("未连接到服务器");
            return null;
        }
        
        try {
            output.writeObject(request);
            output.flush();
            return (Response) input.readObject();
        } catch (IOException | ClassNotFoundException e) {
            System.err.println("发送请求失败: " + e.getMessage());
            connected = false;
            return null;
        }
    }
    
    public boolean login(String username, String password) {
        Request request = new Request(MessageType.LOGIN);
        request.setUsername(username);
        request.setPassword(password);
        
        Response response = sendRequest(request);
        
        if (response != null && response.getType() == MessageType.LOGIN_SUCCESS) {
            this.currentUser = username;
            System.out.println(response.getMessage());
            return true;
        } else if (response != null) {
            System.out.println("登录失败: " + response.getMessage());
            return false;
        }
        return false;
    }
    
    public List<BookInfo> getBookList() {
        Request request = new Request(MessageType.GET_BOOK_LIST);
        Response response = sendRequest(request);
        
        if (response != null && response.isSuccess()) {
            this.bookList = response.getBookList();
            return bookList;
        }
        return null;
    }
    
    public BookInfo getBookInfo(String bookId) {
        Request request = new Request(MessageType.GET_BOOK_INFO);
        request.setBookId(bookId);
        
        Response response = sendRequest(request);
        
        if (response != null && response.isSuccess()) {
            this.currentBook = response.getBookInfo();
            this.currentBookId = bookId;
            this.currentPage = response.getProgress();
            return currentBook;
        }
        return null;
    }
    
    public PageContent getPage(String bookId, int pageNumber) {
        Request request = new Request(MessageType.GET_PAGE);
        request.setBookId(bookId);
        request.setPageNumber(pageNumber);
        
        Response response = sendRequest(request);
        
        if (response != null && response.isSuccess()) {
            PageContent pageContent = response.getPageContent();
            if (pageContent != null) {
                this.currentBookId = bookId;
                this.currentPage = pageContent.getPageNumber();
            }
            return pageContent;
        } else if (response != null) {
            System.err.println("获取页面失败: " + response.getMessage());
        }
        return null;
    }
    
    public PageContent getCurrentPage() {
        if (currentBookId == null) {
            return null;
        }
        return getPage(currentBookId, currentPage);
    }
    
    public PageContent previousPage() {
        if (currentBookId == null || currentPage <= 1) {
            return null;
        }
        return getPage(currentBookId, currentPage - 1);
    }
    
    public PageContent nextPage() {
        if (currentBookId == null) {
            return null;
        }
        return getPage(currentBookId, currentPage + 1);
    }
    
    public PageContent goToPage(int pageNumber) {
        if (currentBookId == null) {
            return null;
        }
        return getPage(currentBookId, pageNumber);
    }
    
    public boolean saveProgress(String bookId, int pageNumber) {
        Request request = new Request(MessageType.SAVE_PROGRESS);
        request.setBookId(bookId);
        request.setProgress(pageNumber);
        
        Response response = sendRequest(request);
        return response != null && response.isSuccess();
    }
    
    public int getProgress(String bookId) {
        Request request = new Request(MessageType.GET_PROGRESS);
        request.setBookId(bookId);
        
        Response response = sendRequest(request);
        if (response != null && response.isSuccess()) {
            return response.getProgress();
        }
        return 1;
    }
    
    public boolean isConnected() {
        return connected;
    }
    
    public String getCurrentUser() {
        return currentUser;
    }
    
    public String getCurrentBookId() {
        return currentBookId;
    }
    
    public int getCurrentPage() {
        return currentPage;
    }
    
    public BookInfo getCurrentBook() {
        return currentBook;
    }
    
    public List<BookInfo> getCachedBookList() {
        return bookList;
    }
}
