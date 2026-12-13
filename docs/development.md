# 接入光之种

[返回模组首页](../README.md)

Minecraft 26.1.2，NeoForge 26.1.2.130，JDK 25。Mod ID 为 `seed_of_light`，发布坐标 `org.unitego:SeedOfLight:<modVersion>`，版本见 [gradle.properties](../gradle.properties)。无其他业务 Mod 前置。

使用 `./gradlew classes test` 编译与测试，`runClient`、`runServer` 为独立开发入口。消费项目默认在同级 `SeedOfLight` 目录存在时使用 Gradle 复合构建。没有源码检出时，先在此仓库执行 `./gradlew publishToMavenLocal`，再由业务仓库按版本解析。当前没有预设公共发布仓库。

## 兼容范围

此版本为迁移阶段。旧整合项目依然提供完整战斗技能、动画和部分属性注册；本仓库尚不是它的全部运行时替代品。
