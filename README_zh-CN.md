[English](README.md) | **简体中文**


# ZeroProxy

🚀 **一个极致轻量、零依赖的 Java 8 反向代理实现。完美解决“子目录代理时前端绝对路径导致的 404 穿透问题”。**

## 🌟 为什么造这个轮子？

在日常开发和内部系统部署中，我们经常需要把不同的 Web 应用统一挂载到一个域名的不同子目录下。例如：
- `http://localhost:8080/oa` -> `https://oa.xxx.com`
- `http://localhost:8080/crm` -> `https://crm.xxx.com`

**痛点：前端绝对路径导致 404**
当我们通过 `/oa` 访问目标网站时，如果该网站的前端代码写死了绝对路径（如 `<script src="/js/app.js">` 或者是 React/Vue 中调用的 `fetch('/api/login')`），浏览器会直接向代理服务器的根路径 `http://localhost:8080/api/login` 发起请求。
因为丢失了 `/oa` 这个上下文前缀，代理服务器无法将请求正确路由给对应的后端，从而导致 **404 Not Found**。

常规的解决方案要么是**强行修改源站代码**（工作量大且不可控），要么是通过 Nginx 编写复杂的 `sub_filter` 正则替换 HTML 内容。

## 💡 核心亮点：Referer 智能推断路由

本项目**不依赖 Spring Boot，不依赖 Maven/Gradle，仅靠一个单文件 `.java` 即可运行**（完美兼容 Java 8）。

**工作原理：**
**坚决不修改源网站代码。**
我们利用 HTTP 协议自带的 `Referer` 头。当浏览器从 `/oa` 页面发起 `/api/login` 资源请求时，会自动带上 `Referer: http://localhost:8080/oa`。
代理程序在遇到未知的根路径（如 `/api`、`/js`）时，会：
1. 提取请求头中的 `Referer`。
2. 解析 `Referer` 的路径部分（如 `/oa`）。
3. 去路由表中查找 `/oa` 对应的目标服务器。
4. 将该未知请求无缝转发到对应的目标服务器上。

这样，即使多个代理站点都使用了同名的 `/api` 接口，代理也能根据 `Referer` 完美区分并将它们路由回各自正确的归属站点，互相不打架。

---

## 🛠️ 快速开始

### 1. 环境要求
- JDK 8 或更高版本（本项目基于 `HttpServer` 和 `HttpURLConnection` 构建）。

### 2. 配置路由
打开 `ZeroProxy.java`，在静态代码块中修改你的路由映射：
```java
static {
    ROUTES.put("/oa", "https://oa.xxx.com");
    ROUTES.put("/crm", "https://crm.xxx.com");
    ROUTES.put("/shop", "https://shop.xxx.com");
}
```

### 3. 编译与运行
由于是单文件源码，不需要构建工具：
```bash
# 编译
javac ZeroProxy.java

# 运行 (默认监听 8080 端口)
java ZeroProxy
```
访问 `http://localhost:8080/oa` 即可看到效果！

---

## 🐳 Docker 部署 (以 Alpine 为例)

如果你使用的是仅包含 JRE 的精简镜像（例如 `bladex/alpine-java:8_server-jre_cn_unlimited`），你需要先在有 JDK 的环境（或者宿主机）编译好 `.class` 文件。

```bash
# 1. 在宿主机编译
javac ZeroProxy.java

# 2. 挂载当前目录并运行容器
docker run -d --name minimal-proxy \
  -p 8080:8080 \
  -v $(pwd):/app -w /app \
  bladex/alpine-java:8_server-jre_cn_unlimited java ZeroProxy
```

## 📄 License
MIT License
