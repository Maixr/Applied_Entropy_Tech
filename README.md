# AE2 熵变科技（AE2 Entropy Tech）

面向 **Applied Energistics 2** 的 NeoForge 1.21.1 附属模组，为 AE2 扩展陨石生产线、熵存储与高级机器。

[![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1-blue)](https://www.minecraft.net/)
[![NeoForge](https://img.shields.io/badge/NeoForge-21.1.x-orange)](https://neoforged.net/)
[![License](https://img.shields.io/badge/License-MIT-green)](LICENSE)

---

## ✨ 内容

### 陨石生产线

- **陨石繁育仓**：以活性陨与陨石粉为原料培育陨孕矿；
- **贫陨 / 富陨催化室**：使用活性陨与流体（水 / 岩浆）按概率产出各类陨孕矿，两档各有不同的矿池、能耗与升级槽；
- **离心降解室**：将陨孕矿降解为对应的粗矿 / 矿物；
- 以上机器均为**数据驱动配方**（每台机器每种产物一条 JSON 配方，可被数据包覆盖或被 KubeJS 删除），
  完整字段表与魔改方法见 [docs/RECIPES.md](docs/RECIPES.md)。

### AE2 扩展

- **烈焰人自习室**：由 Create 的烈焰人燃烧室经「陨算盘」转化而来的独立合成 CPU。
  接入 ME 网络后占用 1 个频道，直接出现在终端的 CPU 列表中，可接收并执行合成任务、可查看逐物品详情与取消任务。

  | 燃烧状态 | 可用存储 | 并行 |
  |---|---|---|
  | 未点燃 | 256 B | — |
  | 加热（燃料） | 1024 B | 2 |
  | 超级加热（烈焰蛋糕） | 4096 B | 4 |

  工作时（燃烧状态）会冒出音符粒子，Jade 显示燃烧状态与剩余燃烧时间；拆除后掉落烈焰人燃烧室。
- **恒熵存储系统**：1k / 4k / 16k / 64k / 256k 存储元件与组件；
- **逆熵装配反应室**：熵相关加工机器；
- **原始系列机器**：原始控制器、原始磁盘驱动器、原始人调试终端、原始人列处理器、俺寻思能发电机等；
- **陨孕矿系列**：29 种陨孕矿、压缩陨矿杂质 / 纯质（×1 ~ ×9）、多种特殊陨石材料。

### 辅助功能

- **JEI**：所有机器加工配方均有对应分类与概率显示；
- **Jade**：显示烈焰人自习室的燃烧状态与剩余燃烧时间；
- **GuideME**：游戏内指南（长按 G）。

## 📦 安装

1. 安装 Minecraft **1.21.1** 与 **NeoForge 21.1.x**；
2. 将本模组的 jar 放入 `mods` 文件夹；
3. 安装以下必需前置：

| 前置 | 版本 |
|---|---|
| Applied Energistics 2 (`ae2`) | ≥ 19.2.18 |
| AE2AddonLib (`ae2addonlib`) | ≥ 1.0.3 |
| Thunderbolt (`thunderbolt`) | ≥ 2.0.0 |
| Create (`create`) | ≥ 6.0.10 |
| GuideME (`guideme`) | ≥ 21.1.0 |

可选兼容：JEI、Jade、AdvancedAE、ExtendedAE、NeoECOAE、Mekanism Utilities、AnvilCraft、PasterDream、DreamMod 等。

## 🔧 魔改与数据驱动配方

机器加工配方全部存放于 `data/entropy_tech/recipe/` 下，**配方 id 即文件名**（`entropy_tech:<文件名>`），JSON 中同时显式写出了 `"id"` 字段。
支持三种方式修改：

- **数据包覆盖**：在数据包中放同路径的 `data/entropy_tech/recipe/<name>.json`；
- **KubeJS 删除**：`ServerEvents.recipes(e => e.remove({ id: 'entropy_tech:xxx' }))`；
- **KubeJS 新增**：`event.custom({...}).id('...')`。

字段含义、默认值、全部配方 id 与示例见 [docs/RECIPES.md](docs/RECIPES.md)。

## 🛠 从源码构建

需要 **JDK 21**。

1. 按 [libs/README.md](libs/README.md) 把编译期依赖 jar 放入 `libs/`；
2. 执行 `./gradlew build`（本机离线环境可加 `--offline`）；
3. 产物位于 `build/libs/entropy_tech-<版本>-neoforge+mc1.21.1.jar`。

开发者文档（架构、踩坑、交接、变更记录）位于 [docs/](docs/) 与 [AGENTS.md](AGENTS.md)。

## 📄 许可

[MIT](LICENSE) © Maixr
