package com.bookreader.server;

import com.bookreader.common.Config;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public class ConnectionManager {
    private static ConnectionManager instance;
    private final Semaphore connectionSemaphore;
    private final List<Integer> waitingQueue;
    private final ReadWriteLock queueLock;
    private int nextQueueNumber;
    
    private ConnectionManager() {
        this.connectionSemaphore = new Semaphore(Config.MAX_CONNECTIONS, true);
        this.waitingQueue = new ArrayList<>();
        this.queueLock = new ReentrantReadWriteLock();
        this.nextQueueNumber = 0;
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
    
    public boolean tryAcquire(long timeout, TimeUnit unit) throws InterruptedException {
        return connectionSemaphore.tryAcquire(timeout, unit);
    }
    
    public void acquire() throws InterruptedException {
        connectionSemaphore.acquire();
    }
    
    public void release() {
        connectionSemaphore.release();
    }
    
    public int enterQueue() {
        queueLock.writeLock().lock();
        try {
            nextQueueNumber++;
            waitingQueue.add(nextQueueNumber);
            System.out.println("客户端 " + nextQueueNumber + " 进入排队，当前队列: " + waitingQueue);
            return nextQueueNumber;
        } finally {
            queueLock.writeLock().unlock();
        }
    }
    
    public void leaveQueue(int queueNumber) {
        queueLock.writeLock().lock();
        try {
            waitingQueue.remove((Integer) queueNumber);
            System.out.println("客户端 " + queueNumber + " 离开排队，当前队列: " + waitingQueue);
        } finally {
            queueLock.writeLock().unlock();
        }
    }
    
    public int getQueuePosition(int queueNumber) {
        queueLock.readLock().lock();
        try {
            int index = waitingQueue.indexOf(queueNumber);
            return index >= 0 ? index + 1 : -1;
        } finally {
            queueLock.readLock().unlock();
        }
    }
    
    public int getWaitingCount() {
        queueLock.readLock().lock();
        try {
            return waitingQueue.size();
        } finally {
            queueLock.readLock().unlock();
        }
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
    
    public String getQueueStatus() {
        queueLock.readLock().lock();
        try {
            return "活跃连接: " + getActiveConnections() + "/" + Config.MAX_CONNECTIONS +
                   ", 排队中: " + waitingQueue.size() + " 人" +
                   (waitingQueue.size() > 0 ? " (排队号: " + waitingQueue + ")" : "");
        } finally {
            queueLock.readLock().unlock();
        }
    }
}
