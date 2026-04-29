package com.bookreader.server;

import com.bookreader.common.*;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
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
                    System.out.println("等待客户端连接... " + connectionManager.getQueueStatus());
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
            ObjectOutputStream output = null;
            ObjectInputStream input = null;
            int myQueueNumber = -1;
            
            try {
                socket.setSoTimeout(Config.SOCKET_TIMEOUT);
                output = new ObjectOutputStream(socket.getOutputStream());
                output.flush();
                input = new ObjectInputStream(socket.getInputStream());
                
                if (connectionManager.tryAcquire()) {
                    System.out.println("连接已接受，" + connectionManager.getQueueStatus());
                    
                    Response readyResponse = new Response(MessageType.QUEUE_NOTIFY);
                    readyResponse.setSuccess(true);
                    readyResponse.setQueuePosition(0);
                    readyResponse.setTotalQueue(0);
                    readyResponse.setMessage("连接已建立，可以开始使用");
                    output.writeObject(readyResponse);
                    output.flush();
                    
                    processClient(socket, input, output);
                    return;
                }
                
                System.out.println("连接数已达上限，客户端进入排队...");
                
                myQueueNumber = connectionManager.enterQueue();
                int initialPosition = connectionManager.getQueuePosition(myQueueNumber);
                int totalWaiting = connectionManager.getWaitingCount();
                
                Response queueResponse = new Response(MessageType.QUEUE_POSITION);
                queueResponse.setSuccess(true);
                queueResponse.setQueuePosition(initialPosition);
                queueResponse.setTotalQueue(totalWaiting);
                queueResponse.setMessage("当前排队位置: 第 " + initialPosition + " 位，共 " + totalWaiting + " 人等待");
                output.writeObject(queueResponse);
                output.flush();
                
                System.out.println("客户端 " + socket.getInetAddress() + " 分配排队号: " + myQueueNumber + 
                                   ", 位置: " + initialPosition + "/" + totalWaiting);
                
                final ObjectOutputStream finalOutput = output;
                final ObjectInputStream finalInput = input;
                final AtomicBoolean cancelled = new AtomicBoolean(false);
                final AtomicBoolean acquired = new AtomicBoolean(false);
                final int finalQueueNumber = myQueueNumber;
                
                Thread queueListener = new Thread(() -> {
                    try {
                        while (!cancelled.get() && !acquired.get()) {
                            try {
                                Request request = (Request) finalInput.readObject();
                                if (request != null && request.getType() == MessageType.CANCEL_QUEUE) {
                                    cancelled.set(true);
                                    System.out.println("客户端 " + socket.getInetAddress() + " (排队号 " + finalQueueNumber + ") 取消排队");
                                    
                                    connectionManager.leaveQueue(finalQueueNumber);
                                    
                                    Response cancelResponse = new Response(MessageType.QUEUE_CANCELLED);
                                    cancelResponse.setSuccess(true);
                                    cancelResponse.setMessage("排队已取消");
                                    synchronized (finalOutput) {
                                        finalOutput.writeObject(cancelResponse);
                                        finalOutput.flush();
                                    }
                                    break;
                                }
                            } catch (IOException e) {
                                if (!cancelled.get() && !acquired.get()) {
                                    System.err.println("排队监听出错: " + e.getMessage());
                                    cancelled.set(true);
                                }
                                break;
                            } catch (ClassNotFoundException e) {
                                System.err.println("无效的请求类型: " + e.getMessage());
                            }
                        }
                    } catch (Exception e) {
                        System.err.println("排队监听器异常: " + e.getMessage());
                        cancelled.set(true);
                    }
                });
                queueListener.setDaemon(true);
                queueListener.start();
                
                try {
                    long startTime = System.currentTimeMillis();
                    long maxWaitMillis = Config.MAX_QUEUE_WAIT_MINUTES * 60 * 1000;
                    int lastPosition = initialPosition;
                    int lastTotal = totalWaiting;
                    
                    while (!cancelled.get()) {
                        long elapsed = System.currentTimeMillis() - startTime;
                        if (elapsed > maxWaitMillis) {
                            System.out.println("排队超时: " + socket.getInetAddress() + " (排队号 " + myQueueNumber + ")");
                            connectionManager.leaveQueue(myQueueNumber);
                            
                            Response timeoutResponse = new Response(MessageType.ERROR);
                            timeoutResponse.setSuccess(false);
                            timeoutResponse.setMessage("排队超时（" + Config.MAX_QUEUE_WAIT_MINUTES + "分钟），请稍后重试");
                            synchronized (finalOutput) {
                                finalOutput.writeObject(timeoutResponse);
                                finalOutput.flush();
                            }
                            cancelled.set(true);
                            break;
                        }
                        
                        if (connectionManager.tryAcquire(1, TimeUnit.SECONDS)) {
                            acquired.set(true);
                            connectionManager.leaveQueue(myQueueNumber);
                            
                            System.out.println("排队客户端 " + socket.getInetAddress() + " (排队号 " + myQueueNumber + ") 已获得连接");
                            
                            Response notifyResponse = new Response(MessageType.QUEUE_NOTIFY);
                            notifyResponse.setSuccess(true);
                            notifyResponse.setQueuePosition(0);
                            notifyResponse.setTotalQueue(0);
                            notifyResponse.setMessage("排队结束，等待了 " + formatElapsedTime(elapsed) + "，现在可以开始使用");
                            synchronized (finalOutput) {
                                finalOutput.writeObject(notifyResponse);
                                finalOutput.flush();
                            }
                            
                            processClient(socket, finalInput, finalOutput);
                            break;
                        }
                        
                        int currentPos = connectionManager.getQueuePosition(myQueueNumber);
                        int currentTotal = connectionManager.getWaitingCount();
                        
                        if (currentPos < 0) {
                            System.err.println("排队号 " + myQueueNumber + " 不在队列中，可能已被移除");
                            cancelled.set(true);
                            break;
                        }
                        
                        if (currentPos != lastPosition || currentTotal != lastTotal) {
                            lastPosition = currentPos;
                            lastTotal = currentTotal;
                            
                            String estimatedWait = estimateWaitTime(currentPos);
                            
                            Response posUpdate = new Response(MessageType.QUEUE_POSITION);
                            posUpdate.setSuccess(true);
                            posUpdate.setQueuePosition(currentPos);
                            posUpdate.setTotalQueue(currentTotal);
                            posUpdate.setMessage("位置更新: 第 " + currentPos + " 位，共 " + currentTotal + " 人等待" + 
                                               (estimatedWait != null ? "，预计等待 " + estimatedWait : ""));
                            
                            synchronized (finalOutput) {
                                finalOutput.writeObject(posUpdate);
                                finalOutput.flush();
                            }
                            
                            System.out.println("客户端 " + socket.getInetAddress() + " (排队号 " + myQueueNumber + 
                                               ") 位置更新: " + currentPos + "/" + currentTotal);
                        }
                    }
                    
                } catch (InterruptedException e) {
                    System.err.println("排队等待被中断: " + socket.getInetAddress());
                    Thread.currentThread().interrupt();
                    if (myQueueNumber > 0) {
                        connectionManager.leaveQueue(myQueueNumber);
                    }
                }
                
            } catch (Exception e) {
                System.err.println("处理连接时异常: " + e.getMessage());
                if (myQueueNumber > 0) {
                    connectionManager.leaveQueue(myQueueNumber);
                }
            } finally {
                closeSocket(socket);
            }
        });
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
            return null;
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
    
    private void processClient(Socket socket, ObjectInputStream input, ObjectOutputStream output) {
        try {
            ClientHandler handler = new ClientHandler(socket, input, output);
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
