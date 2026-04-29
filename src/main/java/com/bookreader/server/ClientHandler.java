package com.bookreader.server;

import com.bookreader.common.*;

import java.io.*;
import java.net.Socket;
import java.util.List;

public class ClientHandler implements Runnable {
    private final Socket socket;
    private ObjectInputStream input;
    private ObjectOutputStream output;
    private String currentUser;
    private String currentBookId;
    private int currentPage;
    private boolean isLoggedIn;
    private boolean running;
    
    public ClientHandler(Socket socket) {
        this.socket = socket;
        this.isLoggedIn = false;
        this.running = true;
    }
    
    @Override
    public void run() {
        try {
            output = new ObjectOutputStream(socket.getOutputStream());
            input = new ObjectInputStream(socket.getInputStream());
            
            System.out.println("客户端已连接: " + socket.getInetAddress());
            
            while (running) {
                try {
                    Request request = (Request) input.readObject();
                    handleRequest(request);
                } catch (EOFException e) {
                    System.out.println("客户端断开连接: " + socket.getInetAddress());
                    break;
                } catch (ClassNotFoundException e) {
                    System.err.println("接收请求时出错: " + e.getMessage());
                    sendError("无效的请求格式");
                }
            }
        } catch (IOException e) {
            System.err.println("客户端处理错误: " + e.getMessage());
        } finally {
            cleanup();
        }
    }
    
    private void handleRequest(Request request) {
        MessageType type = request.getType();
        System.out.println("收到请求: " + type + " 来自用户: " + (currentUser != null ? currentUser : "未登录"));
        
        switch (type) {
            case LOGIN:
                handleLogin(request);
                break;
            case GET_BOOK_LIST:
                handleGetBookList();
                break;
            case GET_BOOK_INFO:
                handleGetBookInfo(request);
                break;
            case GET_PAGE:
                handleGetPage(request);
                break;
            case SAVE_PROGRESS:
                handleSaveProgress(request);
                break;
            case GET_PROGRESS:
                handleGetProgress(request);
                break;
            case LOGOUT:
                handleLogout();
                break;
            default:
                sendError("未知的请求类型");
        }
    }
    
    private void handleLogin(Request request) {
        String username = request.getUsername();
        String password = request.getPassword();
        
        Response response = new Response(MessageType.LOGIN);
        
        if (UserManager.getInstance().validateUser(username, password)) {
            this.currentUser = username;
            this.isLoggedIn = true;
            response.setType(MessageType.LOGIN_SUCCESS);
            response.setSuccess(true);
            response.setMessage("登录成功，欢迎 " + username);
            System.out.println("用户登录成功: " + username);
        } else {
            response.setType(MessageType.LOGIN_FAILED);
            response.setSuccess(false);
            response.setMessage("用户名或密码错误");
            System.out.println("用户登录失败: " + username);
        }
        
        sendResponse(response);
    }
    
    private void handleGetBookList() {
        if (!isLoggedIn) {
            sendError("请先登录");
            return;
        }
        
        List<BookInfo> bookList = BookManager.getInstance().getBookList();
        Response response = new Response(MessageType.BOOK_LIST);
        response.setSuccess(true);
        response.setBookList(bookList);
        sendResponse(response);
    }
    
    private void handleGetBookInfo(Request request) {
        if (!isLoggedIn) {
            sendError("请先登录");
            return;
        }
        
        String bookId = request.getBookId();
        BookInfo bookInfo = BookManager.getInstance().getBookInfo(bookId);
        
        Response response = new Response(MessageType.BOOK_INFO);
        if (bookInfo != null) {
            response.setSuccess(true);
            response.setBookInfo(bookInfo);
            
            int progress = ProgressManager.getInstance().getProgress(currentUser, bookId);
            response.setProgress(progress);
        } else {
            response.setSuccess(false);
            response.setMessage("图书不存在");
        }
        sendResponse(response);
    }
    
    private void handleGetPage(Request request) {
        if (!isLoggedIn) {
            sendError("请先登录");
            return;
        }
        
        String bookId = request.getBookId();
        int pageNumber = request.getPageNumber();
        
        if (pageNumber <= 0) {
            pageNumber = ProgressManager.getInstance().getProgress(currentUser, bookId);
        }
        
        PageContent pageContent = BookManager.getInstance().getPage(bookId, pageNumber);
        
        Response response = new Response(MessageType.PAGE_CONTENT);
        if (pageContent != null) {
            this.currentBookId = bookId;
            this.currentPage = pageContent.getPageNumber();
            response.setSuccess(true);
            response.setPageContent(pageContent);
            
            ProgressManager.getInstance().saveProgress(currentUser, bookId, currentPage);
        } else {
            response.setSuccess(false);
            response.setMessage("无法获取页面内容");
        }
        sendResponse(response);
    }
    
    private void handleSaveProgress(Request request) {
        if (!isLoggedIn) {
            sendError("请先登录");
            return;
        }
        
        String bookId = request.getBookId();
        int progress = request.getProgress();
        
        ProgressManager.getInstance().saveProgress(currentUser, bookId, progress);
        
        Response response = new Response(MessageType.SAVE_SUCCESS);
        response.setSuccess(true);
        response.setMessage("进度已保存");
        sendResponse(response);
    }
    
    private void handleGetProgress(Request request) {
        if (!isLoggedIn) {
            sendError("请先登录");
            return;
        }
        
        String bookId = request.getBookId();
        int progress = ProgressManager.getInstance().getProgress(currentUser, bookId);
        
        Response response = new Response(MessageType.PROGRESS_DATA);
        response.setSuccess(true);
        response.setProgress(progress);
        sendResponse(response);
    }
    
    private void handleLogout() {
        this.isLoggedIn = false;
        this.currentUser = null;
        this.currentBookId = null;
        this.running = false;
        
        Response response = new Response(MessageType.LOGOUT);
        response.setSuccess(true);
        response.setMessage("已退出登录");
        sendResponse(response);
        
        System.out.println("用户已退出登录");
    }
    
    private void sendError(String message) {
        Response response = new Response(MessageType.ERROR);
        response.setSuccess(false);
        response.setMessage(message);
        sendResponse(response);
    }
    
    private void sendResponse(Response response) {
        try {
            output.writeObject(response);
            output.flush();
        } catch (IOException e) {
            System.err.println("发送响应失败: " + e.getMessage());
            running = false;
        }
    }
    
    private void cleanup() {
        try {
            if (input != null) input.close();
            if (output != null) output.close();
            if (socket != null && !socket.isClosed()) socket.close();
        } catch (IOException e) {
            System.err.println("清理资源时出错: " + e.getMessage());
        }
        
        ConnectionManager.getInstance().release();
        System.out.println("客户端连接已关闭，活跃连接: " + ConnectionManager.getInstance().getActiveConnections());
    }
}
