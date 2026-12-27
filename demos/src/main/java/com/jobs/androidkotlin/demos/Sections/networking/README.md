# 网络请求 Section

![Jobs出品，必属精品](https://picsum.photos/1500/400)

<!-- jobs-toc:start -->
<!-- jobs-toc:source {"v":2,"token":"[toc]"} -->
<details>
<summary>📚 目录（点击展开 / 收起）</summary>

- [🔥 前言](#%E5%89%8D%E8%A8%80)
- [一、示例与源码](#details)

</details>
<!-- jobs-toc:end -->

---

## 🔥 <span id="前言">前言</span>

> 当前总行数：28（有效行，不计空行、以 # 开头的行和代码围栏行，代码正文计入）

在功能实验室首页展开「网络请求」进入本组。以下入口与应用目录使用同一组 ID，跨组共用的实现通过源码链接定位。

真实请求和 WebSocket 连接由 [JobsKotlinNetworking](../../../../../../../../../../JobsByGradle/JobsKotlinNetworking/) 处理。离线分支使用示例自带的数据，CONNECT 入口展示代理隧道说明。

## 一、<span id="details">示例与源码</span> <a href="#前言" style="font-size:17px; color:green;"><b>🔼</b></a> <a href="#🔚" style="font-size:17px; color:green;"><b>🔽</b></a>

本组实现或页面文件有 [NetworkLabs.kt](<NetworkLabs.kt>)、[LanChatLab.kt](<LanChatLab.kt>)。

| 应用内入口 | 路由 ID | 源码或分派 |
| --- | --- | --- |
| 请求接口 | `JobsNetworkingListDemoVC.requestAPI` | [NetworkLabs.kt](<NetworkLabs.kt>) |
| 上传文件 | `JobsNetworkingListDemoVC.uploadFile` | [NetworkLabs.kt](<NetworkLabs.kt>) |
| 同步并发请求 | `JobsNetworkingListDemoVC.concurrentRequests` | [NetworkLabs.kt](<NetworkLabs.kt>) |
| 下载文件到本地 | `JobsNetworkingListDemoVC.downloadToLocal` | [NetworkLabs.kt](<NetworkLabs.kt>) |
| 一般数据请求 | `JobsNetworkingListDemoVC.generalRequest` | [NetworkLabs.kt](<NetworkLabs.kt>) |
| 🌍 JobsNetworking 本地模拟数据 | `JobsNetworkingDemoVC` | [NetworkLabs.kt](<NetworkLabs.kt>) |
| GET | `YTKNetworkDemoVC.GET` | [NetworkLabs.kt](<NetworkLabs.kt>) |
| POST | `YTKNetworkDemoVC.POST` | [NetworkLabs.kt](<NetworkLabs.kt>) |
| PUT | `YTKNetworkDemoVC.PUT` | [NetworkLabs.kt](<NetworkLabs.kt>) |
| DELETE | `YTKNetworkDemoVC.DELETE` | [NetworkLabs.kt](<NetworkLabs.kt>) |
| PATCH | `YTKNetworkDemoVC.PATCH` | [NetworkLabs.kt](<NetworkLabs.kt>) |
| HEAD | `YTKNetworkDemoVC.HEAD` | [NetworkLabs.kt](<NetworkLabs.kt>) |
| OPTIONS | `YTKNetworkDemoVC.OPTIONS` | [NetworkLabs.kt](<NetworkLabs.kt>) |
| CONNECT | `YTKNetworkDemoVC.CONNECT` | [NetworkLabs.kt](<NetworkLabs.kt>) |
| TRACE | `YTKNetworkDemoVC.TRACE` | [NetworkLabs.kt](<NetworkLabs.kt>) |
| ↔️ WebSocket 双向通信 | `JobsWebSocketDemoVC` | [LanChatLab.kt](./LanChatLab.kt) |
| 🛜 Moya网络请求框架 | `MoyaDemoVC` | [NetworkLabs.kt](<NetworkLabs.kt>) |
| 🛜 Alamofire网络请求框架 | `AFDemoVC` | [NetworkLabs.kt](<NetworkLabs.kt>) |

<a id="🔚" href="#前言" style="font-size:17px; color:green; font-weight:bold;">我是有底线的➤点我回到首页</a>
