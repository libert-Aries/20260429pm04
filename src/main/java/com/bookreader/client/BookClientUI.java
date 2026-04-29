package com.bookreader.client;

import com.bookreader.common.BookInfo;
import com.bookreader.common.Config;
import com.bookreader.common.PageContent;

import java.util.List;
import java.util.Scanner;

public class BookClientUI {
    private final Scanner scanner;
    private BookClient client;
    private boolean running;
    
    public BookClientUI() {
        this.scanner = new Scanner(System.in);
        this.running = true;
    }
    
    public void start() {
        printWelcome();
        
        while (running) {
            if (client == null || !client.isConnected()) {
                if (!connectToServer()) {
                    System.out.print("是否重试连接? (y/n): ");
                    String choice = scanner.nextLine().trim().toLowerCase();
                    if (!choice.equals("y")) {
                        running = false;
                    }
                    continue;
                }
            }
            
            if (client.getCurrentUser() == null) {
                if (!doLogin()) {
                    System.out.print("是否重新登录? (y/n): ");
                    String choice = scanner.nextLine().trim().toLowerCase();
                    if (!choice.equals("y")) {
                        client.disconnect();
                        client = null;
                    }
                    continue;
                }
            }
            
            showMainMenu();
        }
        
        cleanup();
        System.out.println("谢谢使用，再见！");
    }
    
    private void printWelcome() {
        System.out.println();
        System.out.println("========================================");
        System.out.println("    欢迎使用在线图书阅读器");
        System.out.println("========================================");
        System.out.println();
    }
    
    private boolean connectToServer() {
        System.out.println("正在连接到服务器...");
        System.out.print("请输入服务器地址 (默认 localhost): ");
        String host = scanner.nextLine().trim();
        if (host.isEmpty()) {
            host = "localhost";
        }
        
        System.out.print("请输入端口号 (默认 " + Config.SERVER_PORT + "): ");
        String portStr = scanner.nextLine().trim();
        int port = Config.SERVER_PORT;
        if (!portStr.isEmpty()) {
            try {
                port = Integer.parseInt(portStr);
            } catch (NumberFormatException e) {
                System.out.println("无效的端口号，使用默认端口");
            }
        }
        
        client = new BookClient(host, port);
        return client.connect();
    }
    
    private boolean doLogin() {
        System.out.println();
        System.out.println("-------- 登录 --------");
        System.out.print("用户名: ");
        String username = scanner.nextLine().trim();
        if (username.isEmpty()) {
            System.out.println("用户名不能为空");
            return false;
        }
        
        System.out.print("密码: ");
        String password = scanner.nextLine().trim();
        
        return client.login(username, password);
    }
    
    private void showMainMenu() {
        System.out.println();
        System.out.println("======== 主菜单 ========");
        System.out.println("当前用户: " + client.getCurrentUser());
        System.out.println("------------------------");
        System.out.println("1. 浏览图书列表");
        System.out.println("2. 继续阅读上次的书");
        System.out.println("3. 退出登录");
        System.out.println("4. 退出程序");
        System.out.println("------------------------");
        System.out.print("请选择 (1-4): ");
        
        String choice = scanner.nextLine().trim();
        
        switch (choice) {
            case "1":
                showBookList();
                break;
            case "2":
                continueReading();
                break;
            case "3":
                client.disconnect();
                client = null;
                break;
            case "4":
                running = false;
                break;
            default:
                System.out.println("无效的选择，请重新输入");
        }
    }
    
    private void showBookList() {
        System.out.println();
        System.out.println("-------- 图书列表 --------");
        
        List<BookInfo> books = client.getBookList();
        if (books == null || books.isEmpty()) {
            System.out.println("暂无可用图书");
            return;
        }
        
        for (int i = 0; i < books.size(); i++) {
            BookInfo book = books.get(i);
            int progress = client.getProgress(book.getId());
            System.out.printf("%d. %s [阅读进度: 第%d页/%d页]%n", 
                (i + 1), book, progress, book.getTotalPages());
        }
        
        System.out.println();
        System.out.print("请选择要阅读的图书编号 (输入 0 返回): ");
        
        try {
            int choice = Integer.parseInt(scanner.nextLine().trim());
            if (choice == 0) {
                return;
            }
            if (choice < 1 || choice > books.size()) {
                System.out.println("无效的编号");
                return;
            }
            
            BookInfo selectedBook = books.get(choice - 1);
            startReading(selectedBook);
            
        } catch (NumberFormatException e) {
            System.out.println("请输入有效的数字");
        }
    }
    
    private void continueReading() {
        System.out.println("\n正在恢复上次阅读...");
        List<BookInfo> books = client.getBookList();
        if (books == null || books.isEmpty()) {
            System.out.println("暂无图书");
            return;
        }
        
        for (BookInfo book : books) {
            int progress = client.getProgress(book.getId());
            if (progress > 1) {
                System.out.println("找到未读完的书: " + book);
                client.getBookInfo(book.getId());
                startReading(book);
                return;
            }
        }
        
        System.out.println("没有找到未读完的书，请从图书列表选择");
        showBookList();
    }
    
    private void startReading(BookInfo book) {
        System.out.println();
        System.out.println("正在打开: " + book.getTitle());
        
        client.getBookInfo(book.getId());
        int startPage = client.getCurrentPage();
        PageContent page = client.getCurrentPageContent();
        
        if (page == null) {
            System.out.println("无法打开图书");
            return;
        }
        
        System.out.println("自动恢复到上次阅读位置: 第 " + startPage + " 页");
        
        while (true) {
            displayPage(page);
            
            System.out.println();
            System.out.println("操作: [P]上一页  [N]下一页  [G]跳转  [S]保存进度  [Q]返回");
            System.out.print("请选择: ");
            
            String input = scanner.nextLine().trim().toUpperCase();
            
            if (input.isEmpty()) {
                page = client.nextPage();
                if (page == null) {
                    System.out.println("已经是最后一页了");
                    page = client.getCurrentPageContent();
                }
                continue;
            }
            
            switch (input.charAt(0)) {
                case 'P':
                    page = client.previousPage();
                    if (page == null) {
                        System.out.println("已经是第一页了");
                        page = client.getCurrentPageContent();
                    }
                    break;
                    
                case 'N':
                    page = client.nextPage();
                    if (page == null) {
                        System.out.println("已经是最后一页了");
                        page = client.getCurrentPageContent();
                    }
                    break;
                    
                case 'G':
                    System.out.print("请输入页码 (1-" + book.getTotalPages() + "): ");
                    try {
                        int pageNum = Integer.parseInt(scanner.nextLine().trim());
                        page = client.goToPage(pageNum);
                        if (page == null) {
                            System.out.println("无效的页码");
                            page = client.getCurrentPageContent();
                        }
                    } catch (NumberFormatException e) {
                        System.out.println("请输入有效的数字");
                    }
                    break;
                    
                case 'S':
                    client.saveProgress(client.getCurrentBookId(), client.getCurrentPage());
                    System.out.println("进度已保存");
                    break;
                    
                case 'Q':
                    System.out.println("正在保存阅读进度...");
                    client.saveProgress(client.getCurrentBookId(), client.getCurrentPage());
                    return;
                    
                default:
                    System.out.println("无效的命令");
            }
        }
    }
    
    private void displayPage(PageContent page) {
        System.out.println();
        System.out.println("========================================");
        System.out.println("  第 " + page.getPageNumber() + " 页 / 共 " + page.getTotalPages() + " 页");
        System.out.println("========================================");
        System.out.println();
        System.out.print(page.getContent());
        System.out.println();
        System.out.println("----------------------------------------");
        
        String status = "";
        if (!page.isHasPrevious()) {
            status += "[第一页] ";
        }
        if (!page.isHasNext()) {
            status += "[最后一页] ";
        }
        if (!status.isEmpty()) {
            System.out.println(status);
        }
    }
    
    private void cleanup() {
        if (client != null) {
            client.disconnect();
        }
        if (scanner != null) {
            scanner.close();
        }
    }
    
    public static void main(String[] args) {
        BookClientUI ui = new BookClientUI();
        
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\n正在退出...");
        }));
        
        ui.start();
    }
}
