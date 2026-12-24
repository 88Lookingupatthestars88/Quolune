# Quolune

**让中文书籍里的角色，都拥有属于自己的声音。**

Quolune 是一款中国古风界面风格的安卓中文听书应用，完全免费、没有广告。无论导入现代小说、古典文学还是其他中文书籍，都可以自动识别角色，为每个角色分配不同音色，让朗读像一场真正的多人有声剧。

[![GitHub Stars](https://img.shields.io/github/stars/88Lookingupatthestars88/Quolune?style=flat-square)](https://github.com/88Lookingupatthestars88/Quolune/stargazers)
[![Latest Release](https://img.shields.io/github/v/release/88Lookingupatthestars88/Quolune?style=flat-square)](https://github.com/88Lookingupatthestars88/Quolune/releases/latest)
[![License](https://img.shields.io/badge/license-GPL--3.0-blue?style=flat-square)](LICENSE)

**[直接下载 Android APK](https://github.com/88Lookingupatthestars88/Quolune/releases/latest)** · [查看所有版本](https://github.com/88Lookingupatthestars88/Quolune/releases) · [报告问题](https://github.com/88Lookingupatthestars88/Quolune/issues)

## 星标历史

图表展示项目获得 GitHub Star 的变化趋势。

[![Quolune 星标历史](https://api.star-history.com/svg?repos=88Lookingupatthestars88/Quolune&type=date)](https://www.star-history.com/#88Lookingupatthestars88/Quolune&Date)

## 为什么值得试试

- **角色自动识别**：内置角色识别算法，可以从中文书籍中找出角色，并分析旁白和不同人物的对白。
- **多角色朗读**：逐句分配旁白、主角和配角的声音，适用于现代小说、古典文学及各类中文书籍。
- **多种朗读来源**：可使用手机自带朗读引擎，也可接入多家云端语音服务。
- **可定制音色**：调整语速和音调，选择、克隆或描述生成自己的声音。
- **中文古风界面**：阅读、试音、派角和定音统一在一套中国古风界面中。
- **系统朗读引擎**：可把 Quolune 设为 Android 系统 TTS，引擎效果覆盖其他应用。
- **完全免费、没有广告**：应用本身不收费、不投放广告；云端服务的费用由对应服务商自行决定。
- **本地优先**：书籍、阅读位置、角色表和音色配置保存在本机；不使用账号体系。

## 看看它是什么样

<p>
  <a href="docs/images/library.jpg"><img src="docs/images/library.jpg" width="49%" alt="Quolune 专属书库（点击查看大图）"></a>
  <a href="docs/images/reading.jpg"><img src="docs/images/reading.jpg" width="49%" alt="Quolune 阅读与朗读控制（点击查看大图）"></a>
</p>

<p>
  <a href="docs/images/casting.jpg"><img src="docs/images/casting.jpg" width="49%" alt="Quolune 角色识别与分派（点击查看大图）"></a>
  <a href="docs/images/voice-tuning.jpg"><img src="docs/images/voice-tuning.jpg" width="49%" alt="Quolune 音色试听与定音（点击查看大图）"></a>
</p>

截图已裁去手机状态栏与系统导航栏；点击图片可打开大图。派角页面会列出识别出的角色；阅读时可以逐句指定说话人，也可以交给已配置的 AI 服务继续分配。朗读控制支持切章、切句、语速调整、定时关闭和连续朗读。

## 快速开始

### 1. 下载并安装

前往 [最新 Release](https://github.com/88Lookingupatthestars88/Quolune/releases/latest)，下载 **Quolune-8.0.apk** 并安装。

首次启动时，请阅读并确认用户协议与隐私政策。

### 2. 导入一本书

1. 打开“书房”。
2. 点击右上角的“+”，选择设备上的本地书籍文件。
3. 选中书籍进入阅读页。

当前支持导入 `.txt` 和 `.epub` 中文书籍。

Quolune 不提供书籍内容，也不负责获取、下载或搜索书籍。请只导入你合法拥有或已获授权使用的内容。

### 3. 选择朗读方式

在“音色”页面有两种常见选择：

- **使用手机已有的朗读引擎**：适合想要离线、免服务商费用的用户。
- **配置云端语音服务**：可接入服务商提供的音色；首次使用前需要在对应服务商完成账号、接口和密钥配置。

应用本身完全免费且没有广告。云端语音服务是否收费，以各服务商的规则为准；使用本机朗读引擎时不需要向服务商付费。

测试配置时先选择音色、试听一句，再调整语速和音调。你也可以保存多组音色配置，在不同书籍或角色中切换。

可使用的平台包括小米 MiMo、硅基流动、火山引擎、MiniMax、阿里百炼、OpenAI、DeepSeek、Kimi、智谱，以及 OpenAI 兼容接口。

> 云端语音服务由其提供方独立运营。使用前请了解其费用、隐私政策和文本处理规则；Quolune 不为第三方服务背书。

<img src="docs/images/providers.jpg" width="72%" alt="Quolune 第三方语音服务配置">

### 4. 为角色分配声音

1. 在阅读页打开“派角”或“这本怎么读”。
2. 查看已经识别出的角色。
3. 为旁白、对白或具体角色选择音色。
4. 对仍未分配的句子逐句指定；可用已配置的 AI 服务协助分配。
5. 返回阅读页开始朗读。

以下分配方式都可以使用：

- 手动逐句指定角色。
- 为角色批量选择音色。
- 让 AI 根据上下文分配不确定的句子。
- 设置旁白、对白和角色朗读规则，统一调整整本书的朗读方式。

### 5. 试听和定时朗读

在“试听”页面选择声音，试听不同的例句，并调整语速与音调；在阅读页可以设置定时关闭、上一句、下一句、上一章和下一章。

## 主要功能

| 功能 | 说明 |
| --- | --- |
| 本地阅读与朗读 | 导入本地书籍后可在应用内阅读并朗读 |
| 多角色播讲 | 自动识别角色并为角色分配音色 |
| AI 角色分配 | 对无法识别的句子调用已配置的 AI 服务协助判断 |
| 本机朗读引擎 | 使用系统已安装的离线语音引擎 |
| 云端语音服务 | 接入主流语音服务商及 OpenAI 兼容接口 |
| 音色克隆与生成 | 支持录音复刻，也支持按描述生成音色 |
| 音色包迁移 | 导入导出音色配置，在其他设备继续使用 |
| 系统 TTS 引擎 | 在 Android 系统朗读设置中启用 Quolune |
| 阅读控制 | 支持定时关闭、连续朗读、切章、切句与倍速 |

## 如何作为系统朗读引擎使用

在 Android 系统的文字转语音设置中选择 Quolune，再选择需要的引擎和音色。配置完成后，支持文本朗读功能的其他应用也可以调用这里的声音。

不同手机厂商的系统设置入口可能略有差异，一般可以在：

**设置 → 辅助功能或其他设置 → 阅读与朗读/文字转语音**

中找到对应选项。

## 作为本地应用使用

Quolune 不具备服务器，也不设账号系统。

导入的书籍、阅读位置、角色表、音色配置和服务商密钥全部保存在本机应用私有目录，不上传、不同步。系统备份和换机迁移规则请见 [隐私政策](PRIVACY.md)。

本应用不会主动收集个人信息。只有在使用系统朗读引擎时，应用才会查询本机已安装的朗读语音包，以便列出可用声音。

详细的数据流向、权限用途和第三方说明见 [隐私政策](PRIVACY.md)。

## 项目许可

Quolune 使用 [GPL-3.0](LICENSE) 开源许可证。

以安装包形式分发时，完整源代码位于本仓库；版权与源码说明见 [NOTICE](NOTICE)。

## 隐私与内容责任

Quolune 是本地阅读工具，不提供任何书籍内容，也不参与书籍的获取、购买、下载、搜索或传播。用户应自行确认导入内容来源合法，并对导入内容承担责任。

使用本应用需要阅读并同意：

- [《用户协议》](USER_AGREEMENT.md)
- [《隐私政策》](PRIVACY.md)

首次启动时会展示上述文件，拒绝同意后应用会退出，不进入功能界面。

## 支持这个项目

Quolune 由一个人独立维护，欢迎 Star、分享和反馈。如果你已经在使用它并希望项目继续更新，也欢迎通过爱发电支持：

[前往爱发电支持 Quolune](https://afdian.com/a/Lookingupatthestars)

捐助不是使用前提。参与测试、提交问题、建议功能、参与开发或把项目分享给需要朗读中文书籍的朋友，同样是在帮助 Quolune 走得更远。

## 作者

B 站 UP 主 **仰望星空才能无所畏惧**
