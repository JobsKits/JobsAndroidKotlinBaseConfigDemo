# Android Kotlin/JobsByGradle

[![Android Kotlin](https://img.shields.io/badge/Android-Kotlin-14765d?logo=android)](https://developer.android.com/)

![Jobs出品，必属精品](https://picsum.photos/1500/400)

<!-- jobs-toc:start -->
<!-- jobs-toc:source {"v":2,"token":"[toc]"} -->
<details>
<summary>📚 目录（点击展开 / 收起）</summary>

- [🔥 前言](#%E5%89%8D%E8%A8%80)
- [一、组件目录](#jobs-toc-heading-2)
- [二、构建与验收](#jobs-toc-heading-3)

</details>
<!-- jobs-toc:end -->

---

## 🔥 <span id="前言">前言</span>

> 当前总行数：27（有效行，不计空行、以 # 开头的行和代码围栏行，代码正文计入）

本目录包含 13 个原生 Kotlin 组件。[本地官网](./.官网/index.html)和各子站顶栏可切换三种主题与十种语言，默认跟随系统。浏览器保存选择，示例代码保留原文。 [Pages 发布路径](https://jobskits.github.io/JobsAndroidKotlinBaseConfigDemo/JobsByGradle/) · [模块清单](./modules.gradle) · [独立示例](./Example/)。线上路径以部署结果为准。

## <span id="jobs-toc-heading-2" data-jobs-toc="v2">一、组件目录 <a href="#前言">🔼</a> <a href="#🔚">🔽</a></span><!-- jobs-toc:heading-end -->

| 组件 | 分组 | 用途 | 官网 |
| --- | --- | --- | --- |
| [JobsKotlinUI](./JobsKotlinUI/README.md) | 界面基础 | 样式与反馈 | [本地](./JobsKotlinUI/.官网/index.html) · [Pages](https://jobskits.github.io/JobsAndroidKotlinBaseConfigDemo/JobsByGradle/JobsKotlinUI/) |
| [JobsKotlinAuth](./JobsKotlinAuth/README.md) | 界面基础 | 登录与注册 | [本地](./JobsKotlinAuth/.官网/index.html) · [Pages](https://jobskits.github.io/JobsAndroidKotlinBaseConfigDemo/JobsByGradle/JobsKotlinAuth/) |
| [JobsKotlinAvatar](./JobsKotlinAvatar/README.md) | 媒体 | 头像历史轮播 | [本地](./JobsKotlinAvatar/.官网/index.html) · [Pages](https://jobskits.github.io/JobsAndroidKotlinBaseConfigDemo/JobsByGradle/JobsKotlinAvatar/) |
| [JobsKotlinRefresh](./JobsKotlinRefresh/README.md) | 界面基础 | 四向边缘刷新 | [本地](./JobsKotlinRefresh/.官网/index.html) · [Pages](https://jobskits.github.io/JobsAndroidKotlinBaseConfigDemo/JobsByGradle/JobsKotlinRefresh/) |
| [JobsKotlinPhotoSource](./JobsKotlinPhotoSource/README.md) | 系统 API | 照片来源选择 | [本地](./JobsKotlinPhotoSource/.官网/index.html) · [Pages](https://jobskits.github.io/JobsAndroidKotlinBaseConfigDemo/JobsByGradle/JobsKotlinPhotoSource/) |
| [JobsKotlinMessages](./JobsKotlinMessages/README.md) | 界面基础 | 消息列表与侧滑 | [本地](./JobsKotlinMessages/.官网/index.html) · [Pages](https://jobskits.github.io/JobsAndroidKotlinBaseConfigDemo/JobsByGradle/JobsKotlinMessages/) |
| [JobsKotlinMediaGrid](./JobsKotlinMediaGrid/README.md) | 媒体 | 九宫格与预览 | [本地](./JobsKotlinMediaGrid/.官网/index.html) · [Pages](https://jobskits.github.io/JobsAndroidKotlinBaseConfigDemo/JobsByGradle/JobsKotlinMediaGrid/) |
| [JobsKotlinMobileDB](./JobsKotlinMobileDB/README.md) | 数据与网络 | 离线消息数据库 | [本地](./JobsKotlinMobileDB/.官网/index.html) · [Pages](https://jobskits.github.io/JobsAndroidKotlinBaseConfigDemo/JobsByGradle/JobsKotlinMobileDB/) |
| [JobsKotlinBarcode](./JobsKotlinBarcode/README.md) | 媒体 | 二维码与条形码 | [本地](./JobsKotlinBarcode/.官网/index.html) · [Pages](https://jobskits.github.io/JobsAndroidKotlinBaseConfigDemo/JobsByGradle/JobsKotlinBarcode/) |
| [JobsKotlinTimer](./JobsKotlinTimer/README.md) | 计时器 | 计时与防抖 | [本地](./JobsKotlinTimer/.官网/index.html) · [Pages](https://jobskits.github.io/JobsAndroidKotlinBaseConfigDemo/JobsByGradle/JobsKotlinTimer/) |
| [JobsKotlinNetworking](./JobsKotlinNetworking/README.md) | 数据与网络 | 请求与实时通信 | [本地](./JobsKotlinNetworking/.官网/index.html) · [Pages](https://jobskits.github.io/JobsAndroidKotlinBaseConfigDemo/JobsByGradle/JobsKotlinNetworking/) |
| [JobsKotlinClipboard](./JobsKotlinClipboard/README.md) | 系统 API | 系统剪贴板 | [本地](./JobsKotlinClipboard/.官网/index.html) · [Pages](https://jobskits.github.io/JobsAndroidKotlinBaseConfigDemo/JobsByGradle/JobsKotlinClipboard/) |
| [JobsKotlinPDF](./JobsKotlinPDF/README.md) | 系统 API | PDF 生成与翻页 | [本地](./JobsKotlinPDF/.官网/index.html) · [Pages](https://jobskits.github.io/JobsAndroidKotlinBaseConfigDemo/JobsByGradle/JobsKotlinPDF/) |

## <span id="jobs-toc-heading-3" data-jobs-toc="v2">二、构建与验收 <a href="#前言">🔼</a> <a href="#🔚">🔽</a></span><!-- jobs-toc:heading-end -->

在工程根运行。第三条命令需要一台已授权的独立测试设备或模拟器。宿主和最小示例分开构建。

```bash
./gradlew verifyJobsByGradle
./gradlew -p JobsByGradle/Example :consumer:assembleDebug
./gradlew --no-parallel verifyJobsOnDevice
```

[源码、测试及官网同步](./AGENTS.md) · [工程入口](../README.md)。独立示例映射本目录下的库，不依赖主工程的应用或页面。

<a id="🔚" href="#前言">我是有底线的➤点我回到首页</a>
