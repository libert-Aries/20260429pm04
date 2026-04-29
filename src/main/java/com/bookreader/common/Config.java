package com.bookreader.common;

public class Config {
    public static final int SERVER_PORT = 8888;
    public static final int MAX_CONNECTIONS = 5;
    public static final int LINES_PER_PAGE = 40;
    public static final String BOOKS_DIRECTORY = "books";
    public static final String DATA_DIRECTORY = "data";
    public static final String CONFIG_DIRECTORY = "config";
    public static final String USER_FILE = "users.properties";
    public static final String PROGRESS_FILE_PREFIX = "progress_";
    public static final String ENCODING = "UTF-8";
    public static final int QUEUE_WAIT_TIME = 1000;
    public static final int QUEUE_POSITION_INTERVAL = 2000;
    public static final int HEARTBEAT_INTERVAL = 10000;
    public static final int HEARTBEAT_TIMEOUT = 30000;
    public static final int SOCKET_TIMEOUT = 60000;
    public static final int MAX_QUEUE_WAIT_MINUTES = 10;
}
