package com.bookreader.client;

import com.bookreader.common.*;

import java.io.*;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.util.List;
import java.util.Scanner;
import java.util.concurrent.atomic.AtomicBoolean;

public class BookClient {
    private final String serverHost;
    private final int serverPort;
    private Socket socket;
    private ObjectOutputStream output;
    private ObjectInputStream input;
    private volatile boolean connected;
    private volatile boolean inQueue;
    private String currentUser;
    private String currentBookId;
    private int currentPage;
    private BookInfo currentBook;
    private List<BookInfo> bookList;
    
    public BookClient(String serverHost, int serverPort) {
        this.serverHost = serverHost;
        this.serverPort = serverPort;
        this.connected = false;
        this.inQueue = false;
        this.currentPage = 0;
    }
    
    public boolean connect() {
        try {
            socket = new Socket(serverHost, serverPort);
            socket.setSoTimeout(Config.SOCKET_TIMEOUT);
            
            output = new ObjectOutputStream(socket.getOutputStream());
            output.flush();
            
            input = new ObjectInputStream(socket.getInputStream());
            
            System.out.println("正在连接服务器...");
            Response initialResponse = (Response) input.readObject();
            
            if (initialResponse == null) {
                System.err.println("服务器无响应");
                cleanup();
                return false;
            }
            
            if (initialResponse.getType() == MessageType.QUEUE_NOTIFY) {
                int position = initialResponse.getQueuePosition();
                if (position == 0) {
                    connected = true;
                    inQueue = false;
                    System.out.println("已连接到服务器: " + serverHost + ":" + serverPort);
                    if (initialResponse.getMessage() != null) {
                        System.out.println(initialResponse.getMessage());
                    }
                    return true;
                }
            }
            
            if (initialResponse.getType() == MessageType.QUEUE_POSITION) {
                return handleQueue(initialResponse);
            }
            
            System.err.println("意外的响应类型: " + initialResponse.getType());
            cleanup();
            return false;
            
        } catch (IOException e) {
            System.err.println("连接服务器失败: " + e.getMessage());
            cleanup();
            return false;
        } catch (ClassNotFoundException e) {
            System.err.println("响应格式错误: " + e.getMessage());
            cleanup();
            return false;
        }
    }
    
    private boolean handleQueue(Response initialResponse) {
        inQueue = true;
        int currentPosition = initialResponse.getQueuePosition();
        int totalWaiting = initialResponse.getTotalQueue();
        
        System.out.println();
        System.out.println("╔════════════════════════════════════════╗");
        System.out.println("║       服务器连接已满，您已进入排队       ║");
        System.out.println("╠════════════════════════════════════════╣");
        System.out.printf("║  当前位置: 第 %d 位 / 共 %d 人等待      ║%n", currentPosition, totalWaiting);
        System.out.println("║  预计等待: " + estimateWaitTime(currentPosition) + "          ║");
        System.out.println("╠════════════════════════════════════════╣");
        System.out.println("║  输入 'C' + 回车 可以取消排队           ║");
        System.out.println("╚════════════════════════════════════════╝");
        System.out.println();
        
        if (initialResponse.getMessage() != null) {
            System.out.println("[系统提示] " + initialResponse.getMessage());
        }
        
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final AtomicBoolean acquired = new AtomicBoolean(false);
        final int[] lastPosition = {currentPosition};
        final int[] lastTotal = {totalWaiting};
        final long[] waitStartTime = {System.currentTimeMillis()};
        
        Thread inputThread = new Thread(() -> {
            Scanner scanner = new Scanner(System.in);
            while (inQueue && !cancelled.get() && !acquired.get()) {
                try {
                    if (System.in.available() > 0) {
                        String line = scanner.nextLine().trim().toUpperCase();
                        if (line.equals("C")) {
                            System.out.println("\n正在取消排队...");
                            cancelled.set(true);
                            try {
                                Request cancelRequest = new Request(MessageType.CANCEL_QUEUE);
                                synchronized (BookClient.this) {
                                    output.writeObject(cancelRequest);
                                    output.flush();
                                }
                            } catch (IOException e) {
                                System.err.println("发送取消请求失败: " + e.getMessage());
                            }
                            break;
                        } else {
                            System.out.println("\n[提示] 输入 'C' + 回车 取消排队，或耐心等待");
                        }
                    }
                    Thread.sleep(100);
                } catch (Exception e) {
                    // ignore
                }
            }
        });
        inputThread.setDaemon(true);
        inputThread.start();
        
        try {
            socket.setSoTimeout(5000);
            
            while (inQueue) {
                if (cancelled.get()) {
                    try {
                        socket.setSoTimeout(3000);
                        Response cancelResponse = (Response) input.readObject();
                        if (cancelResponse != null) {
                            if (cancelResponse.getType() == MessageType.QUEUE_CANCELLED) {
                                System.out.println("排队已取消，您可以稍后重试");
                            } else if (cancelResponse.getType() == MessageType.ERROR) {
                                System.err.println("服务器错误: " + cancelResponse.getMessage());
                            }
                        }
                    } catch (SocketTimeoutException e) {
                        System.out.println("排队已取消");
                    }
                    cleanup();
                    return false;
                }
                
                try {
                    Response response = (Response) input.readObject();
                    
                    if (response == null) {
                        System.err.println("\n服务器断开连接");
                        break;
                    }
                    
                    switch (response.getType()) {
                        case QUEUE_POSITION:
                            int newPos = response.getQueuePosition();
                            int newTotal = response.getTotalQueue();
                            
                            if (newPos != lastPosition[0] || newTotal != lastTotal[0]) {
                                lastPosition[0] = newPos;
                                lastTotal[0] = newTotal;
                                
                                System.out.println();
                                System.out.println("╔════════════════════════════════════════╗");
                                System.out.println("║            排队位置更新                  ║");
                                System.out.println("╠════════════════════════════════════════╣");
                                System.out.printf("║  当前位置: 第 %d 位 / 共 %d 人等待      ║%n", newPos, newTotal);
                                System.out.println("║  预计等待: " + estimateWaitTime(newPos) + "          ║");
                                System.out.println("╚════════════════════════════════════════╝");
                                System.out.println();
                                
                                if (response.getMessage() != null) {
                                    System.out.println("[系统提示] " + response.getMessage());
                                }
                            }
                            break;
                            
                        case QUEUE_NOTIFY:
                            acquired.set(true);
                            inQueue = false;
                            connected = true;
                            
                            long elapsedMs = System.currentTimeMillis() - waitStartTime[0];
                            String elapsedStr = formatElapsedTime(elapsedMs);
                            
                            System.out.println();
                            System.out.println("╔════════════════════════════════════════╗");
                            System.out.println("║            排队结束！                    ║");
                            System.out.println("╠════════════════════════════════════════╣");
                            System.out.println("║  您现在可以使用服务了！                  ║");
                            System.out.println("║  等待时间: " + elapsedStr + "                   ║");
                            System.out.println("╚════════════════════════════════════════╝");
                            System.out.println();
                            
                            if (response.getMessage() != null) {
                                System.out.println("[系统提示] " + response.getMessage());
                            }
                            
                            socket.setSoTimeout(Config.SOCKET_TIMEOUT);
                            return true;
                            
                        case ERROR:
                            System.err.println("\n服务器错误: " + response.getMessage());
                            cleanup();
                            return false;
                            
                        case QUEUE_CANCELLED:
                            System.out.println("\n排队已取消");
                            cleanup();
                            return false;
                            
                        default:
                            System.err.println("\n意外的响应: " + response.getType());
                    }
                    
                } catch (SocketTimeoutException e) {
                    // 超时是正常的，继续循环
                }
            }
            
        } catch (Exception e) {
            System.err.println("\n排队时出错: " + e.getMessage());
        }
        
        cleanup();
        return false;
    }
    
    private String formatElapsedTime(long elapsedMs) {
        long seconds = elapsedMs / 1000;
        if (seconds < 60) {
            return seconds + " 秒";
        }
        long minutes = seconds / 60;
        long remainingSeconds = seconds % 60;
        if (remainingSeconds == 0) {
            return minutes + " 分钟";
        }
        return minutes + " 分 " + remainingSeconds + " 秒";
    }
    
    private String estimateWaitTime(int position) {
        if (position <= 0) {
            return "即将";
        }
        int estimatedMinutes = position * 2;
        if (estimatedMinutes < 1) {
            return "约 1 分钟";
        } else if (estimatedMinutes < 60) {
            return "约 " + estimatedMinutes + " 分钟";
        } else {
            int hours = estimatedMinutes / 60;
            int mins = estimatedMinutes % 60;
            if (mins == 0) {
                return "约 " + hours + " 小时";
            }
            return "约 " + hours + " 小时 " + mins + " 分钟";
        }
    }
    
    public void disconnect() {
        if (inQueue) {
            try {
                Request cancelRequest = new Request(MessageType.CANCEL_QUEUE);
                synchronized (this) {
                    output.writeObject(cancelRequest);
                    output.flush();
                }
            } catch (Exception e) {
                // ignore
            }
        }
        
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
        inQueue = false;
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
    
    public boolean isInQueue() {
        return inQueue;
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
