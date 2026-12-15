# libs/

本目录下的 jar 是**编译期依赖（compileOnly）**，不进产物、也不随本仓库分发（已在 `.gitignore` 中排除）。
构建前请自行准备以下文件放到 `libs/`：

| 文件名 | 说明 |
|---|---|
| `appliedenergistics2-19.2.18.jar` | AE2 19.2.18 |
| `AE2AddonLib-1.0.3-1.21.1.jar` | AE2AddonLib 1.0.3 |
| `thunderbolt-2.0.0.jar` | thunderbolt 2.0.0 |
| `create-1.21.1-6.0.10.jar` | Create 6.0.10 |
| `Guideme` 相关（`guideme-21.1.19.jar`） | Create 文档/指南依赖 |
| `ponder-neoforge-1.0.82+mc1.21.1.jar` | Create 内嵌依赖（编译 Create 类需要） |
| `Registrate-MC1.21-1.3.0+67.jar` | Create 内嵌依赖（编译 Create 类需要） |
| `Jade-1.21.1-NeoForge-15.10.6.jar` | Jade 15.10.6 |
| `jei-1.21.1-neoforge-19.57.0.449.jar` | JEI 19.57.0.449 |

这些 jar 都能从对应模组的官方发布页 / Modrinth / CurseForge 下载。
`build.gradle` 里用了 `compileOnly fileTree(dir: 'libs', include: ['*.jar'])`，放齐即可离线构建。
