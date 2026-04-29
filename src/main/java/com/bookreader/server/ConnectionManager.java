package com.bookreader.server;

import com.bookreader.common.Config;

import java.net.Socket;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;

public class ConnectionManager {
    private static ConnectionManager instance;
    private final Semaphore connectionSemaphore;
    private final List<QueuedClient> waitingQueue;
    private final AtomicInteger activeConnections;
    private final AtomicInteger totalQueued;
    
    private ConnectionManager() {
        this.connectionSemaphore = new Semaphore(Config.MAX_CONNECTIONS, true);
        this.waitingQueue = Collections.synchronizedList(new LinkedList<>());
        this.activeConnections = new AtomicInteger(0);
        this.totalQueued = new AtomicInteger(0);
    }
    
    public static synchronized ConnectionManager getInstance() {
        if (instance == null) {
            instance = new ConnectionManager();
        }
        return instance;
    }
    
    public boolean tryAcquire() {
        return connectionSemaphore.tryAcquire();
    }
    
    public void acquire() throws InterruptedException {
        connectionSemaphore.acquire();
    }
    
    public void release() {
        connectionSemaphore.release();
        activeConnections.decrementAndGet();
        notifyNextInQueue();
    }
    
    public int addToQueue(Socket socket, String username) {
        QueuedClient client = new QueuedClient(socket, username);
        waitingQueue.add(client);
        int position = waitingQueue.size();
        totalQueued.incrementAndGet();
        System.out.println("用户 [" + username + "] 已加入排队，当前位置: " + position);
        return position;
    }
    
    public void removeFromQueue(Socket socket) {
        waitingQueue.removeIf(client -> client.getSocket().equals(socket));
    }
    
    public int getQueuePosition(Socket socket) {
        for (int i = 0; i < waitingQueue.size(); i++) {
            if (waitingQueue.get(i).getSocket().equals(socket)) {
                return i + 1;
            }
        }
        return -1;
    }
    
    public int getQueueSize() {
        return waitingQueue.size();
    }
    
    public int getActiveConnections() {
        return activeConnections.get();
    }
    
    public int getMaxConnections() {
        return Config.MAX_CONNECTIONS;
    }
    
    public int getAvailableSlots() {
        return connectionSemaphore.availablePermits();
    }
    
    private void notifyNextInQueue() {
        if (!waitingQueue.isEmpty() && getAvailableSlots() > 0) {
            System.out.println("有连接槽位可用，通知排队中的客户端...");
        }
    }
    
    public void incrementActiveConnections() {
        activeConnections.incrementAndGet();
    }
    
    public String getQueueStatus() {
        return "活跃连接: " + activeConnections.get() + "/" + Config.MAX_CONNECTIONS +
               ", 排队中: " + waitingQueue.size();
    }
    
    private static class QueuedClient {
        private final Socket socket;
        private final String username;
        private final long joinTime;
        
        public QueuedClient(Socket socket, String username) {
            this.socket = socket;
            this.username = username;
            this.joinTime = System.currentTimeMillis();
        }
        
        public Socket getSocket() {
            return socket;
        }
        
        public String getUsername() {
            return username;
        }
        
        public long getJoinTime() {
            return joinTime;
        }
    }
}
