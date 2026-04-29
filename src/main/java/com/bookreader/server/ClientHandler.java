package com.bookreader.server;

import com.bookreader.common.*;

import java.io.*;
import java.net.Socket;
import java.net.SocketException;
import java.util.List;

public class ClientHandler implements Runnable {
    private final Socket socket;
    private ObjectInputStream input;
    private ObjectOutputStream output;
    private String currentUser;
    private String currentBookId;
    private int currentPage;
    private boolean isLoggedIn;
    private volatile boolean running;
    private final boolean ioStreamsProvided;
    
    public ClientHandler(Socket socket) {
        this.socket = socket;
        this.isLoggedIn = false;
        this.running = true;
        this.ioStreamsProvided = false;
    }
    
    public ClientHandler(Socket socket, ObjectInputStream input, ObjectOutputStream output) {
        this.socket = socket;
        this.input = input;
        this.output = output;
        this.isLoggedIn = false;
        this.running = true;
        this.ioStreamsProvided = true;
    }
    
    @Override
    public void run() {
        try {
            if (!ioStreamsProvided) {
                output = new ObjectOutputStream(socket.getOutputStream());
                output.flush();
                input = new ObjectInputStream(socket.getInputStream());
            }
            
            System.out.println("客户端已连接: " + socket.getInetAddress());
            
            while (running && !socket.isClosed()) {
                try {
                    Request request = (Request) input.readObject();
                    handleRequest(request);
                } catch (EOFException e) {
                    System.out.println("客户端正常断开: " + socket.getInetAddress());
                    break;
                } catch (SocketException e) {
                    System.out.println("客户端连接异常断开: " + socket.getInetAddress());
                    break;
                } catch (ClassNotFoundException e) {
                    System.err.println("接收请求时出错 (无效类型): " + e.getMessage());
                    sendError("无效的请求格式");
                } catch (IOException e) {
                    System.err.println("读取请求时出错: " + e.getMessage());
                    break;
                }
            }
        } catch (IOException e) {
            System.err.println("初始化客户端连接失败: " + e.getMessage());
        } finally {
            cleanup();
        }
    }
    
    private void handleRequest(Request request) {
        if (request == null) {
            sendError("请求为空");
            return;
        }
        
        MessageType type = request.getType();
        System.out.println("收到请求: " + type + " 来自用户: " + (currentUser != null ? currentUser : "未登录"));
        
        try {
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
                    sendError("未知的请求类型: " + type);
            }
        } catch (Exception e) {
            System.err.println("处理请求 " + type + " 时异常: " + e.getMessage());
            sendError("服务器内部错误");
        }
    }
    
    private void handleLogin(Request request) {
        String username = request.getUsername();
        String password = request.getPassword();
        
        Response response = new Response(MessageType.LOGIN);
        
        if (username == null || username.trim().isEmpty()) {
            response.setType(MessageType.LOGIN_FAILED);
            response.setSuccess(false);
            response.setMessage("用户名不能为空");
            System.out.println("登录失败: 用户名为空");
            sendResponse(response);
            return;
        }
        
        if (password == null) {
            response.setType(MessageType.LOGIN_FAILED);
            response.setSuccess(false);
            response.setMessage("密码不能为空");
            System.out.println("登录失败: 密码为空");
            sendResponse(response);
            return;
        }
        
        if (UserManager.getInstance().validateUser(username, password)) {
            this.currentUser = username.trim();
            this.isLoggedIn = true;
            response.setType(MessageType.LOGIN_SUCCESS);
            response.setSuccess(true);
            response.setMessage("登录成功，欢迎 " + currentUser);
            System.out.println("用户登录成功: " + currentUser);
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
        if (bookId == null || bookId.trim().isEmpty()) {
            sendError("图书ID不能为空");
            return;
        }
        
        BookInfo bookInfo = BookManager.getInstance().getBookInfo(bookId);
        
        Response response = new Response(MessageType.BOOK_INFO);
        if (bookInfo != null) {
            response.setSuccess(true);
            response.setBookInfo(bookInfo);
            
            int progress = ProgressManager.getInstance().getProgress(currentUser, bookId);
            response.setProgress(progress);
        } else {
            response.setSuccess(false);
            response.setMessage("图书不存在: " + bookId);
        }
        sendResponse(response);
    }
    
    private void handleGetPage(Request request) {
        if (!isLoggedIn) {
            sendError("请先登录");
            return;
        }
        
        String bookId = request.getBookId();
        if (bookId == null || bookId.trim().isEmpty()) {
            sendError("图书ID不能为空");
            return;
        }
        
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
        
        if (bookId == null || bookId.trim().isEmpty()) {
            sendError("图书ID不能为空");
            return;
        }
        
        if (progress <= 0) {
            sendError("无效的页码");
            return;
        }
        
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
        if (bookId == null || bookId.trim().isEmpty()) {
            sendError("图书ID不能为空");
            return;
        }
        
        int progress = ProgressManager.getInstance().getProgress(currentUser, bookId);
        
        Response response = new Response(MessageType.PROGRESS_DATA);
        response.setSuccess(true);
        response.setProgress(progress);
        sendResponse(response);
    }
    
    private void handleLogout() {
        if (currentBookId != null && currentPage > 0 && currentUser != null) {
            try {
                ProgressManager.getInstance().saveProgress(currentUser, currentBookId, currentPage);
            } catch (Exception e) {
                System.err.println("登出时保存进度失败: " + e.getMessage());
            }
        }
        
        this.isLoggedIn = false;
        this.currentBookId = null;
        this.currentPage = 0;
        this.running = false;
        
        Response response = new Response(MessageType.LOGOUT);
        response.setSuccess(true);
        response.setMessage("已退出登录");
        sendResponse(response);
        
        System.out.println("用户已退出登录: " + currentUser);
        this.currentUser = null;
    }
    
    private void sendError(String message) {
        Response response = new Response(MessageType.ERROR);
        response.setSuccess(false);
        response.setMessage(message);
        sendResponse(response);
    }
    
    private void sendResponse(Response response) {
        if (output == null || socket.isClosed()) {
            System.err.println("无法发送响应: 连接已关闭");
            running = false;
            return;
        }
        
        try {
            output.writeObject(response);
            output.flush();
        } catch (IOException e) {
            System.err.println("发送响应失败: " + e.getMessage());
            running = false;
        }
    }
    
    private void cleanup() {
        System.out.println("正在清理客户端资源...");
        
        if (currentBookId != null && currentPage > 0 && currentUser != null) {
            try {
                ProgressManager.getInstance().saveProgress(currentUser, currentBookId, currentPage);
                System.out.println("阅读进度已自动保存");
            } catch (Exception e) {
                System.err.println("保存进度失败: " + e.getMessage());
            }
        }
        
        if (!ioStreamsProvided) {
            try {
                if (input != null) {
                    input.close();
                }
            } catch (IOException e) {
                System.err.println("关闭输入流时出错: " + e.getMessage());
            }
            
            try {
                if (output != null) {
                    output.close();
                }
            } catch (IOException e) {
                System.err.println("关闭输出流时出错: " + e.getMessage());
            }
        }
        
        try {
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        } catch (IOException e) {
            System.err.println("关闭Socket时出错: " + e.getMessage());
        }
        
        try {
            ConnectionManager.getInstance().release();
            System.out.println("客户端连接已关闭，当前状态: " + ConnectionManager.getInstance().getQueueStatus());
        } catch (Exception e) {
            System.err.println("释放连接时出错: " + e.getMessage());
        }
    }
}
