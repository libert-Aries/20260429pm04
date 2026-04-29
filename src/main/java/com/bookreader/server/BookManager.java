package com.bookreader.server;

import com.bookreader.common.BookInfo;
import com.bookreader.common.Config;
import com.bookreader.common.PageContent;

import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class BookManager {
    private static BookManager instance;
    private Map<String, BookInfo> bookMap;
    private Map<String, List<String>> bookContentCache;
    
    private BookManager() {
        bookMap = new ConcurrentHashMap<>();
        bookContentCache = new ConcurrentHashMap<>();
        loadBooks();
    }
    
    public static synchronized BookManager getInstance() {
        if (instance == null) {
            instance = new BookManager();
        }
        return instance;
    }
    
    private void loadBooks() {
        File booksDir = new File(Config.BOOKS_DIRECTORY);
        if (!booksDir.exists()) {
            booksDir.mkdirs();
            System.out.println("图书目录不存在，已创建: " + booksDir.getAbsolutePath());
            return;
        }
        
        File[] bookFiles = booksDir.listFiles((dir, name) -> 
            name.toLowerCase().endsWith(".txt")
        );
        
        if (bookFiles == null || bookFiles.length == 0) {
            System.out.println("图书目录中没有找到txt文件");
            return;
        }
        
        for (File file : bookFiles) {
            loadBook(file);
        }
        
        System.out.println("已加载 " + bookMap.size() + " 本图书");
    }
    
    private void loadBook(File file) {
        String bookId = generateBookId(file.getName());
        String fileName = file.getName();
        String title = extractTitle(fileName);
        String author = "未知";
        
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), Config.ENCODING))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
            }
        } catch (IOException e) {
            System.err.println("读取图书失败: " + fileName + " - " + e.getMessage());
            return;
        }
        
        if (lines.size() > 0 && lines.get(0).startsWith("书名：")) {
            title = lines.get(0).substring(3).trim();
        }
        if (lines.size() > 1 && lines.get(1).startsWith("作者：")) {
            author = lines.get(1).substring(3).trim();
        }
        
        int totalPages = calculateTotalPages(lines.size());
        
        BookInfo bookInfo = new BookInfo(bookId, title, author, totalPages, fileName);
        bookInfo.setDescription("共 " + lines.size() + " 行");
        
        bookMap.put(bookId, bookInfo);
        bookContentCache.put(bookId, lines);
    }
    
    private String generateBookId(String fileName) {
        return fileName.toLowerCase().replace(".txt", "").replaceAll("[^a-z0-9]", "_");
    }
    
    private String extractTitle(String fileName) {
        String name = fileName;
        if (name.toLowerCase().endsWith(".txt")) {
            name = name.substring(0, name.length() - 4);
        }
        return name;
    }
    
    private int calculateTotalPages(int totalLines) {
        if (totalLines == 0) {
            return 0;
        }
        return (totalLines + Config.LINES_PER_PAGE - 1) / Config.LINES_PER_PAGE;
    }
    
    public List<BookInfo> getBookList() {
        return new ArrayList<>(bookMap.values());
    }
    
    public BookInfo getBookInfo(String bookId) {
        return bookMap.get(bookId);
    }
    
    public PageContent getPage(String bookId, int pageNumber) {
        BookInfo bookInfo = bookMap.get(bookId);
        if (bookInfo == null) {
            return null;
        }
        
        List<String> lines = bookContentCache.get(bookId);
        if (lines == null) {
            return null;
        }
        
        if (pageNumber < 1) {
            pageNumber = 1;
        }
        if (pageNumber > bookInfo.getTotalPages()) {
            pageNumber = bookInfo.getTotalPages();
        }
        
        int startLine = (pageNumber - 1) * Config.LINES_PER_PAGE;
        int endLine = Math.min(startLine + Config.LINES_PER_PAGE, lines.size());
        
        StringBuilder content = new StringBuilder();
        for (int i = startLine; i < endLine; i++) {
            content.append(lines.get(i)).append("\n");
        }
        
        return new PageContent(bookId, pageNumber, bookInfo.getTotalPages(), content.toString());
    }
    
    public void reload() {
        bookMap.clear();
        bookContentCache.clear();
        loadBooks();
    }
}
