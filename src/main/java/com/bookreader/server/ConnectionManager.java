package com.bookreader.server;

import com.bookreader.common.Config;

import java.net.Socket;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicInteger;

public class ConnectionManager {
    private static ConnectionManager instance;
    private final Semaphore connectionSemaphore;
    private final AtomicInteger totalQueued;
    
    private ConnectionManager() {
        this.connectionSemaphore = new Semaphore(Config.MAX_CONNECTIONS, true);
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
        totalQueued.incrementAndGet();
        try {
            connectionSemaphore.acquire();
        } finally {
            totalQueued.decrementAndGet();
        }
    }
    
    public void release() {
        connectionSemaphore.release();
    }
    
    public int getActiveConnections() {
        return Config.MAX_CONNECTIONS - connectionSemaphore.availablePermits();
    }
    
    public int getMaxConnections() {
        return Config.MAX_CONNECTIONS;
    }
    
    public int getAvailableSlots() {
        return connectionSemaphore.availablePermits();
    }
    
    public int getQueueSize() {
        int active = getActiveConnections();
        int queued = totalQueued.get();
        return Math.max(0, queued - active);
    }
    
    public String getQueueStatus() {
        return "活跃连接: " + getActiveConnections() + "/" + Config.MAX_CONNECTIONS +
               ", 排队中: " + getQueueSize();
    }
}
