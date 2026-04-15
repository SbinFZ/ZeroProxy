# ZeroProxy

[**English**](README.md) | [简体中文](README_zh-CN.md)

![Java Support](https://img.shields.io/badge/Java-8%2B-blue.svg)
![License](https://img.shields.io/badge/License-MIT-green.svg)
![Zero Dependencies](https://img.shields.io/badge/Dependencies-0-brightgreen.svg)

🚀 **A zero-dependency, single-file Java 8 reverse proxy.** 
Elegantly solves the infamous **"Absolute Path 404"** issue when proxying target websites under sub-directories using intelligent HTTP `Referer` routing.

## 🌟 Why ZeroProxy?

When deploying multiple web applications under a single domain using sub-directory routing (e.g., `http://localhost:8080/oa` -> `https://oa.xxx.com`), a common and frustrating issue arises:

**The Absolute Path 404 Problem**
If the target website's frontend code uses absolute paths (e.g., `<script src="/js/app.js">` or `fetch('/api/login')`), the browser will send requests directly to the proxy's root (`http://localhost:8080/api/login`), losing the `/oa` context prefix. The proxy server cannot route this request, resulting in a **404 Not Found**.

Traditional solutions require **hardcoding frontend source code** or writing complex `sub_filter` regex rules in Nginx. ZeroProxy fixes this automatically.

## 💡 The Magic: Intelligent Referer Routing

ZeroProxy requires **NO Spring Boot, NO Maven, and NO Gradle**. It's just a pure `.java` file.

**How it works without modifying the target site's code:**
When a browser requests `/api/login` from the `/oa` page, it automatically attaches an HTTP header: `Referer: http://localhost:8080/oa`. 
When ZeroProxy encounters an unknown root path request, it:
1. Extracts the `Referer` header.
2. Parses the path context (e.g., `/oa`).
3. Looks up the target server bound to `/oa`.
4. Seamlessly forwards the request to the correct target server.

This guarantees that even if multiple proxied sites share the exact same `/api` endpoints, ZeroProxy will route them flawlessly without conflicts.

## 🚀 Quick Start

### 1. Requirements
- JDK 8 or higher (Built strictly on native `HttpServer` and `HttpURLConnection`).

### 2. Configure Routes
Open `ZeroProxy.java` and modify your route mappings in the static block:
```java
static {
    ROUTES.put("/oa", "https://oa.xxx.com");
    ROUTES.put("/crm", "https://crm.xxx.com");
    ROUTES.put("/shop", "https://shop.xxx.com");
}
```

### 3. Compile & Run
No build tools required. Just compile and run:
```bash
# Compile
javac ZeroProxy.java

# Run (Listens on port 8080 by default)
java ZeroProxy
```
Visit `http://localhost:8080/oa` and watch the magic happen!

## 🐳 Docker Deployment (Alpine JRE Example)

If you are using a stripped-down JRE image (like `bladex/alpine-java:8_server-jre_cn_unlimited`) that lacks `javac`, compile the `.class` files on your host machine first.

```bash
# 1. Compile on host
javac ZeroProxy.java

# 2. Run in container mapping the directory
docker run -d --name zero-proxy \
  -p 8080:8080 \
  -v $(pwd):/app -w /app \
  bladex/alpine-java:8_server-jre_cn_unlimited java ZeroProxy
```

## 📄 License
Released under the MIT License.
