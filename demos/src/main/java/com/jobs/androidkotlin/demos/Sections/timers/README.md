# 计时器与动画 Section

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

> 当前总行数：26（有效行，不计空行、以 # 开头的行和代码围栏行，代码正文计入）

在功能实验室首页展开「计时器与动画」进入本组。以下入口与应用目录使用同一组 ID，跨组共用的实现通过源码链接定位。

[JobsKotlinTimer](../../../../../../../../../../JobsByGradle/JobsKotlinTimer/) 提供秒表、倒计时、节流和防抖，离页取消定时任务。下拉头像示例使用 [JobsKotlinAvatar](../../../../../../../../../../JobsByGradle/JobsKotlinAvatar/) 和 [JobsKotlinPhotoSource](../../../../../../../../../../JobsByGradle/JobsKotlinPhotoSource/)。

## 一、<span id="details">示例与源码</span> <a href="#前言" style="font-size:17px; color:green;"><b>🔼</b></a> <a href="#🔚" style="font-size:17px; color:green;"><b>🔽</b></a>

本组实现或页面文件有 [TimerLabs.kt](<TimerLabs.kt>)。

| 应用内入口 | 路由 ID | 源码或分派 |
| --- | --- | --- |
| 🐯 节流防抖 | `JobsWorkerDemoVC` | [TimerLabs.kt](<TimerLabs.kt>) |
| 🧠 任务中枢@TaskCenter | `TaskCenterComponentDemoVC` | [ExtraLabs.kt](<../shared/ExtraLabs.kt>) |
| ⏰ 计时器 | `TimerDemoVC` | [ControlLabs.kt](<../shared/ControlLabs.kt>) · [PlatformLabs.kt](<../shared/PlatformLabs.kt>) · [TimerLabs.kt](<TimerLabs.kt>) |
| 🛠️ Jobs时间管理大师 | `JobsTimerMgrDemoVC` | [TimerLabs.kt](<TimerLabs.kt>) |
| 🎲 时时彩@单页面管理多个Timer | `JobsMultiTimerTableDemoVC` | [ExtraLabs.kt](<../shared/ExtraLabs.kt>) |
| 动态时钟图标｜顺/逆时针 | `JobsImageRotationDemoVC` | [TimerLabs.kt](<TimerLabs.kt>) |
| 🏷️ 动效数字按钮 | `AnimatedButtonNumberDemoVC` | [TimerLabs.kt](<TimerLabs.kt>) |
| 🐎 跑马灯 / 🛞 轮播图 | `JobsMarqueeDemoVC` | [TimerLabs.kt](<TimerLabs.kt>) |
| 下拉头像为轮播图 | `JobsAvatarHistoryDemoVC` | [BusinessLabs.kt](<../shared/BusinessLabs.kt>) |
| 💥 倒计时按钮 | `JobsCountdownDemoVC` | [TimerLabs.kt](<TimerLabs.kt>) |
| 时钟 | `ClockDemoVC` | [ControlLabs.kt](<../shared/ControlLabs.kt>) · [TimerLabs.kt](<TimerLabs.kt>) |
| 🎲 抽奖轮盘@仿系统减速曲线 | `LuckyWheelDemoVC` | [ExtraLabs.kt](<../shared/ExtraLabs.kt>) |
| 🧧 红包雨 | `RedPacketRainDemoVC` | [ExtraLabs.kt](<../shared/ExtraLabs.kt>) |
| 💣 任意UIView.layer@导火索倒计时效果 | `JobsCountdownLayerDemoVC` | [TimerLabs.kt](<TimerLabs.kt>) |
| 系统进度条 | `JobsSysProgressDemoVC` | [TimerLabs.kt](<TimerLabs.kt>) |
| 自定义进度条（进度值+前进方向） | `JobsProgressDemoVC` | [TimerLabs.kt](<TimerLabs.kt>) |

<a id="🔚" href="#前言" style="font-size:17px; color:green; font-weight:bold;">我是有底线的➤点我回到首页</a>
