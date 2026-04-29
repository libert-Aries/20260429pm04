package com.bookreader.server;

import com.bookreader.common.Config;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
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
                    Socket socket = serverSocket.accept();
                    
                    if (!running.get()) {
                        socket.close();
                        break;
                    }
                    
                    System.out.println("新连接请求: " + socket.getInetAddress());
                    
                    if (connectionManager.tryAcquire()) {
                        connectionManager.incrementActiveConnections();
                        System.out.println("连接已接受，活跃连接: " + connectionManager.getActiveConnections());
                        threadPool.execute(new ClientHandler(socket));
                    } else {
                        System.out.println("连接数已达上限，客户端将进入排队");
                        handleQueuedConnection(socket);
                    }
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
    
    private void handleQueuedConnection(Socket socket) {
        threadPool.execute(() -> {
            try {
                System.out.println("排队处理线程启动，等待可用槽位...");
                
                while (running.get() && !connectionManager.tryAcquire()) {
                    System.out.println("等待中... 可用槽位: " + connectionManager.getAvailableSlots());
                    Thread.sleep(Config.QUEUE_WAIT_TIME);
                }
                
                if (!running.get()) {
                    socket.close();
                    return;
                }
                
                connectionManager.incrementActiveConnections();
                System.out.println("排队客户端已获得连接，开始处理...");
                threadPool.execute(new ClientHandler(socket));
                
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                System.err.println("排队等待被中断");
                try {
                    socket.close();
                } catch (IOException ex) {
                    // ignore
                }
            } catch (IOException e) {
                System.err.println("处理排队连接时出错: " + e.getMessage());
            }
        });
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
