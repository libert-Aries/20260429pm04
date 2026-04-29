package com.bookreader.server;

import com.bookreader.common.Config;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

public class UserManager {
    private static UserManager instance;
    private Properties userProperties;
    
    private UserManager() {
        userProperties = new Properties();
        loadUsers();
    }
    
    public static synchronized UserManager getInstance() {
        if (instance == null) {
            instance = new UserManager();
        }
        return instance;
    }
    
    private void loadUsers() {
        String userFilePath = Config.CONFIG_DIRECTORY + File.separator + Config.USER_FILE;
        File userFile = new File(userFilePath);
        
        if (!userFile.exists()) {
            System.out.println("用户配置文件不存在: " + userFilePath);
            return;
        }
        
        try (InputStream input = new FileInputStream(userFile)) {
            userProperties.load(input);
            System.out.println("已加载用户配置，共 " + userProperties.size() + " 个用户");
        } catch (IOException e) {
            System.err.println("加载用户配置失败: " + e.getMessage());
        }
    }
    
    public boolean validateUser(String username, String password) {
        if (username == null || password == null || username.trim().isEmpty()) {
            return false;
        }
        
        String storedPassword = userProperties.getProperty(username.trim());
        return storedPassword != null && storedPassword.equals(password);
    }
    
    public boolean userExists(String username) {
        return userProperties.containsKey(username);
    }
    
    public void reload() {
        loadUsers();
    }
}
