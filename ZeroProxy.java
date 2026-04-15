import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.URL;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ZeroProxy {

    // 1. 配置路由映射 (Java 8 写法)
    private static final Map<String, String> ROUTES = new HashMap<>();
    private static final Set<String> IGNORED_HEADERS = new HashSet<>();

    static {
        // 为了方便你本地立即测试看到效果，我将 /oa 暂时指向了 www.baidu.com
        // 你测试完可以改回 https://oa.xxx.com 重新编译运行
        ROUTES.put("/oa", "https://www.baidu.com");
        ROUTES.put("/crm", "https://crm.xxx.com");
        ROUTES.put("/shop", "https://shop.xxx.com");
        ROUTES.put("/test123", "https://myscript-sovi-ai-math-tutor.mysolvex-ai.workers.dev");
        
        // 补充被代理页面所需的根路径请求
        ROUTES.put("/api", "https://myscript-sovi-ai-math-tutor.mysolvex-ai.workers.dev/api");

        // 过滤掉底层协议头，防止 HttpURLConnection 报错或被误导
        IGNORED_HEADERS.add("host");
        IGNORED_HEADERS.add("connection");
        IGNORED_HEADERS.add("content-length");
        IGNORED_HEADERS.add("transfer-encoding");
    }

    public static void main(String[] args) throws Exception {
        // 监听本地 8080 端口
        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
        server.createContext("/", new ProxyHandler());
        server.setExecutor(null);
        server.start();
        
        System.out.println("Java 8 极简反向代理已启动，访问 http://localhost:8080/oa 试试看...");
    }

    static class ProxyHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            String query = exchange.getRequestURI().getQuery();

            // 2. 匹配路由前缀
            String targetBase = null;
            String prefix = "";
            for (Map.Entry<String, String> entry : ROUTES.entrySet()) {
                // 忽略我们刚才加的补充配置，使用正常的逻辑匹配
                if (!entry.getKey().equals("/api") && path.startsWith(entry.getKey())) {
                    targetBase = entry.getValue();
                    prefix = entry.getKey();
                    break;
                }
            }

            // 智能路由核心逻辑：如果URL没有匹配上(比如 /api/answer)，通过 Referer 找它的归属
            if (targetBase == null) {
                String referer = exchange.getRequestHeaders().getFirst("Referer");
                if (referer != null) {
                    try {
                        URL refererUrl = new URL(referer);
                        String refPath = refererUrl.getPath();
                        // 看看这个请求是从哪个页面(属于哪个路由)发出来的
                        for (Map.Entry<String, String> entry : ROUTES.entrySet()) {
                            if (!entry.getKey().equals("/api") && refPath.startsWith(entry.getKey())) {
                                targetBase = entry.getValue();
                                prefix = ""; // 关键：此时由于请求的已经是绝对路径 /api/answer，不需要裁剪 prefix
                                break;
                            }
                        }
                    } catch (Exception e) {
                        // 解析 Referer 失败，忽略
                    }
                }
            }

            // 如果依然没有匹配的路由，返回 404
            if (targetBase == null) {
                sendError(exchange, 404, "Not Found");
                return;
            }

            // 3. 拼接目标 URL
            String remainingPath = path.substring(prefix.length());
            if (!remainingPath.isEmpty() && !remainingPath.startsWith("/")) {
                remainingPath = "/" + remainingPath;
            }
            String targetUrlStr = targetBase + remainingPath + (query != null ? "?" + query : "");

            HttpURLConnection connection = null;
            try {
                // 4. 构建代理请求
                URL targetUrl = new URL(targetUrlStr);
                connection = (HttpURLConnection) targetUrl.openConnection();
                String method = exchange.getRequestMethod();
                connection.setRequestMethod(method);
                connection.setInstanceFollowRedirects(false); // 是否自动跟随302跳转

                // 透传请求头
                for (Map.Entry<String, List<String>> header : exchange.getRequestHeaders().entrySet()) {
                    String key = header.getKey();
                    if (key != null && !IGNORED_HEADERS.contains(key.toLowerCase())) {
                        for (String value : header.getValue()) {
                            connection.addRequestProperty(key, value);
                        }
                    }
                }

                // 如果是 POST/PUT，透传请求 Body
                boolean hasBody = "POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method) || "PATCH".equalsIgnoreCase(method);
                if (hasBody) {
                    connection.setDoOutput(true);
                    try (InputStream is = exchange.getRequestBody(); OutputStream os = connection.getOutputStream()) {
                        copyStream(is, os);
                    }
                }

                // 5. 获取目标服务器响应
                int responseCode = connection.getResponseCode();

                // 透传响应头
                for (Map.Entry<String, List<String>> header : connection.getHeaderFields().entrySet()) {
                    String key = header.getKey();
                    if (key != null && !IGNORED_HEADERS.contains(key.toLowerCase())) {
                        for (String value : header.getValue()) {
                            exchange.getResponseHeaders().add(key, value);
                        }
                    }
                }

                // 6. 将响应写回给客户端 (第二个参数 0 表示启用 chunked 传输，适合代理)
                exchange.sendResponseHeaders(responseCode, 0);

                // 根据状态码决定读取正常的流还是错误流
                InputStream responseStream = (responseCode >= 400) ? ((connection.getErrorStream() != null) ? connection.getErrorStream() : connection.getInputStream()) : connection.getInputStream();
                if (responseStream != null) {
                    try (OutputStream os = exchange.getResponseBody()) {
                        copyStream(responseStream, os);
                    } finally {
                        responseStream.close();
                    }
                } else {
                    exchange.getResponseBody().close();
                }

            } catch (Exception e) {
                e.printStackTrace();
                sendError(exchange, 500, "Proxy Internal Error");
            } finally {
                if (connection != null) {
                    connection.disconnect();
                }
                exchange.close();
            }
        }
    }

    // Java 8 没有 transferTo，需要手动实现流复制
    private static void copyStream(InputStream is, OutputStream os) throws IOException {
        byte[] buffer = new byte[8192];
        int length;
        while ((length = is.read(buffer)) != -1) {
            os.write(buffer, 0, length);
        }
        os.flush();
    }

    private static void sendError(HttpExchange exchange, int code, String msg) throws IOException {
        exchange.sendResponseHeaders(code, msg.length());
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(msg.getBytes());
        }
        exchange.close();
    }
}
