package com.bookreader.client;

import com.bookreader.common.*;

import java.io.*;
import java.net.Socket;
import java.net.SocketException;
import java.util.List;

public class BookClient {
    private final String serverHost;
    private final int serverPort;
    private Socket socket;
    private ObjectOutputStream output;
    private ObjectInputStream input;
    private volatile boolean connected;
    private String currentUser;
    private String currentBookId;
    private int currentPage;
    private BookInfo currentBook;
    private List<BookInfo> bookList;
    
    public BookClient(String serverHost, int serverPort) {
        this.serverHost = serverHost;
        this.serverPort = serverPort;
        this.connected = false;
        this.currentPage = 0;
    }
    
    public boolean connect() {
        try {
            socket = new Socket(serverHost, serverPort);
            socket.setSoTimeout(30000);
            
            output = new ObjectOutputStream(socket.getOutputStream());
            output.flush();
            
            input = new ObjectInputStream(socket.getInputStream());
            
            connected = true;
            System.out.println("已连接到服务器: " + serverHost + ":" + serverPort);
            return true;
        } catch (IOException e) {
            System.err.println("连接服务器失败: " + e.getMessage());
            cleanup();
            return false;
        }
    }
    
    public void disconnect() {
        if (connected && currentBookId != null && currentPage > 0 && currentUser != null) {
            try {
                saveProgressInternal(currentBookId, currentPage);
            } catch (Exception e) {
                // ignore
            }
        }
        
        if (connected && currentUser != null) {
            try {
                Request logoutRequest = new Request(MessageType.LOGOUT);
                sendRequestInternal(logoutRequest);
            } catch (Exception e) {
                // ignore
            }
        }
        
        cleanup();
        System.out.println("已断开连接");
    }
    
    private void cleanup() {
        connected = false;
        currentUser = null;
        currentBookId = null;
        currentPage = 0;
        currentBook = null;
        
        try {
            if (input != null) {
                input.close();
            }
        } catch (IOException e) {
            // ignore
        }
        
        try {
            if (output != null) {
                output.close();
            }
        } catch (IOException e) {
            // ignore
        }
        
        try {
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        } catch (IOException e) {
            // ignore
        }
        
        input = null;
        output = null;
        socket = null;
    }
    
    private Response sendRequestInternal(Request request) throws IOException, ClassNotFoundException {
        if (!connected || output == null || input == null) {
            throw new IOException("未连接到服务器");
        }
        
        synchronized (this) {
            output.writeObject(request);
            output.flush();
            return (Response) input.readObject();
        }
    }
    
    private Response sendRequest(Request request) {
        if (!connected) {
            System.err.println("未连接到服务器");
            return null;
        }
        
        try {
            return sendRequestInternal(request);
        } catch (SocketException e) {
            System.err.println("连接已断开: " + e.getMessage());
            cleanup();
            return null;
        } catch (IOException e) {
            System.err.println("发送请求时IO错误: " + e.getMessage());
            cleanup();
            return null;
        } catch (ClassNotFoundException e) {
            System.err.println("响应类型错误: " + e.getMessage());
            return null;
        }
    }
    
    public boolean login(String username, String password) {
        if (username == null || username.trim().isEmpty()) {
            System.err.println("用户名不能为空");
            return false;
        }
        
        if (password == null) {
            System.err.println("密码不能为空");
            return false;
        }
        
        Request request = new Request(MessageType.LOGIN);
        request.setUsername(username.trim());
        request.setPassword(password);
        
        Response response = sendRequest(request);
        
        if (response != null && response.getType() == MessageType.LOGIN_SUCCESS) {
            this.currentUser = username.trim();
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
        
        if (response != null) {
            System.err.println("获取图书列表失败: " + response.getMessage());
        }
        return null;
    }
    
    public BookInfo getBookInfo(String bookId) {
        if (bookId == null || bookId.trim().isEmpty()) {
            System.err.println("图书ID不能为空");
            return null;
        }
        
        Request request = new Request(MessageType.GET_BOOK_INFO);
        request.setBookId(bookId);
        
        Response response = sendRequest(request);
        
        if (response != null && response.isSuccess()) {
            this.currentBook = response.getBookInfo();
            this.currentBookId = bookId;
            this.currentPage = response.getProgress();
            return currentBook;
        }
        
        if (response != null) {
            System.err.println("获取图书信息失败: " + response.getMessage());
        }
        return null;
    }
    
    public PageContent getPage(String bookId, int pageNumber) {
        if (bookId == null || bookId.trim().isEmpty()) {
            System.err.println("图书ID不能为空");
            return null;
        }
        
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
    
    public PageContent getCurrentPageContent() {
        if (currentBookId == null) {
            System.err.println("当前没有选择图书");
            return null;
        }
        return getPage(currentBookId, currentPage);
    }
    
    public PageContent previousPage() {
        if (currentBookId == null || currentPage <= 1) {
            System.err.println("已经是第一页了");
            return null;
        }
        return getPage(currentBookId, currentPage - 1);
    }
    
    public PageContent nextPage() {
        if (currentBookId == null) {
            System.err.println("当前没有选择图书");
            return null;
        }
        return getPage(currentBookId, currentPage + 1);
    }
    
    public PageContent goToPage(int pageNumber) {
        if (currentBookId == null) {
            System.err.println("当前没有选择图书");
            return null;
        }
        if (pageNumber < 1) {
            System.err.println("页码不能小于1");
            return null;
        }
        return getPage(currentBookId, pageNumber);
    }
    
    private boolean saveProgressInternal(String bookId, int pageNumber) throws IOException, ClassNotFoundException {
        Request request = new Request(MessageType.SAVE_PROGRESS);
        request.setBookId(bookId);
        request.setProgress(pageNumber);
        
        Response response = sendRequestInternal(request);
        return response != null && response.isSuccess();
    }
    
    public boolean saveProgress(String bookId, int pageNumber) {
        if (bookId == null || bookId.trim().isEmpty()) {
            System.err.println("图书ID不能为空");
            return false;
        }
        
        if (pageNumber <= 0) {
            System.err.println("无效的页码");
            return false;
        }
        
        try {
            return saveProgressInternal(bookId, pageNumber);
        } catch (Exception e) {
            System.err.println("保存进度失败: " + e.getMessage());
            return false;
        }
    }
    
    public int getProgress(String bookId) {
        if (bookId == null || bookId.trim().isEmpty()) {
            System.err.println("图书ID不能为空");
            return 1;
        }
        
        Request request = new Request(MessageType.GET_PROGRESS);
        request.setBookId(bookId);
        
        Response response = sendRequest(request);
        if (response != null && response.isSuccess()) {
            return response.getProgress();
        }
        
        if (response != null) {
            System.err.println("获取进度失败: " + response.getMessage());
        }
        return 1;
    }
    
    public boolean isConnected() {
        return connected && socket != null && !socket.isClosed();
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
