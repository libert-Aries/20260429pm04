package com.bookreader.server;

import com.bookreader.common.Config;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class BookServer {
    private final int port;
    private ServerSocket serverSocket;
    private final ExecutorService threadPool;
    private final AtomicBoolean running;
    private final ConnectionManager connectionManager;
    
    public BookServer() {
        this(Config.SERVER_PORT);
    }
    
    public BookServer(int port) {
        this.port = port;
        this.threadPool = Executors.newCachedThreadPool();
        this.running = new AtomicBoolean(false);
        this.connectionManager = ConnectionManager.getInstance();
    }
    
    public void start() {
        try {
            serverSocket = new ServerSocket(port);
            serverSocket.setSoTimeout(1000);
            running.set(true);
            
            System.out.println("========================================");
            System.out.println("    在线图书阅读器服务端已启动");
            System.out.println("========================================");
            System.out.println("监听端口: " + port);
            System.out.println("最大连接数: " + Config.MAX_CONNECTIONS);
            System.out.println("每页行数: " + Config.LINES_PER_PAGE);
            System.out.println("========================================");
            
            UserManager.getInstance();
            BookManager.getInstance();
            ProgressManager.getInstance();
            
            while (running.get()) {
                try {
                    System.out.println("等待客户端连接... 当前状态: " + connectionManager.getQueueStatus());
                    Socket socket;
                    try {
                        socket = serverSocket.accept();
                    } catch (SocketTimeoutException e) {
                        continue;
                    }
                    
                    if (!running.get()) {
                        closeSocket(socket);
                        break;
                    }
                    
                    System.out.println("新连接请求: " + socket.getInetAddress());
                    handleConnection(socket);
                    
                } catch (IOException e) {
                    if (running.get()) {
                        System.err.println("接受连接时出错: " + e.getMessage());
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("服务端启动失败: " + e.getMessage());
            e.printStackTrace();
        } finally {
            stop();
        }
    }
    
    private void handleConnection(Socket socket) {
        threadPool.execute(() -> {
            try {
                int initialQueueSize = connectionManager.getQueueSize();
                int availableSlots = connectionManager.getAvailableSlots();
                
                if (availableSlots > 0) {
                    if (connectionManager.tryAcquire()) {
                        System.out.println("连接已接受，活跃连接: " + connectionManager.getActiveConnections());
                        processClient(socket);
                        return;
                    }
                }
                
                System.out.println("连接数已达上限，客户端进入排队，当前排队位置: " + (initialQueueSize + 1));
                
                try {
                    connectionManager.acquire();
                    System.out.println("排队客户端已获得连接，开始处理...");
                    processClient(socket);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    System.err.println("排队等待被中断: " + socket.getInetAddress());
                    closeSocket(socket);
                }
                
            } catch (Exception e) {
                System.err.println("处理连接时出错: " + e.getMessage());
                closeSocket(socket);
            }
        });
    }
    
    private void processClient(Socket socket) {
        try {
            ClientHandler handler = new ClientHandler(socket);
            handler.run();
        } catch (Exception e) {
            System.err.println("客户端处理异常: " + e.getMessage());
        }
    }
    
    private void closeSocket(Socket socket) {
        if (socket != null && !socket.isClosed()) {
            try {
                socket.close();
            } catch (IOException e) {
                // ignore
            }
        }
    }
    
    public void stop() {
        running.set(false);
        
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException e) {
            System.err.println("关闭服务端Socket时出错: " + e.getMessage());
        }
        
        threadPool.shutdown();
        System.out.println("服务端已停止");
    }
    
    public static void main(String[] args) {
        int port = Config.SERVER_PORT;
        
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException e) {
                System.out.println("无效的端口号，使用默认端口: " + Config.SERVER_PORT);
            }
        }
        
        BookServer server = new BookServer(port);
        
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\n正在关闭服务端...");
            server.stop();
        }));
        
        server.start();
    }
}
