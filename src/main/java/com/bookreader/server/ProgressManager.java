package com.bookreader.server;

import com.bookreader.common.Config;

import java.io.*;
import java.util.Properties;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public class ProgressManager {
    private static ProgressManager instance;
    private final ReadWriteLock lock = new ReentrantReadWriteLock();
    
    private ProgressManager() {
        ensureDataDirectory();
    }
    
    public static synchronized ProgressManager getInstance() {
        if (instance == null) {
            instance = new ProgressManager();
        }
        return instance;
    }
    
    private void ensureDataDirectory() {
        File dataDir = new File(Config.DATA_DIRECTORY);
        if (!dataDir.exists()) {
            dataDir.mkdirs();
        }
    }
    
    private String getProgressFilePath(String username) {
        return Config.DATA_DIRECTORY + File.separator + 
               Config.PROGRESS_FILE_PREFIX + username + ".properties";
    }
    
    private Properties loadProgress(String username) {
        Properties progress = new Properties();
        String filePath = getProgressFilePath(username);
        File file = new File(filePath);
        
        if (!file.exists()) {
            return progress;
        }
        
        try (InputStream input = new FileInputStream(file)) {
            progress.load(input);
        } catch (IOException e) {
            System.err.println("加载阅读进度失败: " + e.getMessage());
        }
        return progress;
    }
    
    private void saveProgress(String username, Properties progress) {
        String filePath = getProgressFilePath(username);
        File file = new File(filePath);
        
        try (OutputStream output = new FileOutputStream(file)) {
            progress.store(output, "Reading Progress for user: " + username);
        } catch (IOException e) {
            System.err.println("保存阅读进度失败: " + e.getMessage());
        }
    }
    
    public int getProgress(String username, String bookId) {
        lock.readLock().lock();
        try {
            Properties progress = loadProgress(username);
            String value = progress.getProperty(bookId);
            if (value != null) {
                try {
                    return Integer.parseInt(value);
                } catch (NumberFormatException e) {
                    return 1;
                }
            }
            return 1;
        } finally {
            lock.readLock().unlock();
        }
    }
    
    public void saveProgress(String username, String bookId, int pageNumber) {
        lock.writeLock().lock();
        try {
            Properties progress = loadProgress(username);
            progress.setProperty(bookId, String.valueOf(pageNumber));
            saveProgress(username, progress);
        } finally {
            lock.writeLock().unlock();
        }
    }
    
    public Properties getAllProgress(String username) {
        lock.readLock().lock();
        try {
            return loadProgress(username);
        } finally {
            lock.readLock().unlock();
        }
    }
}
