# 光之种 Lib · Seed of Light

Minecraft 26.1.2，NeoForge 26.1.2.130，JDK 25。Mod ID 为 `seed_of_light`，发布坐标 `org.unitego:SeedOfLight:0.1.0`。无其他业务 Mod 前置。

使用 `./gradlew classes test` 编译与测试，`runClient`、`runServer` 为独立开发入口。消费项目默认在同级 `SeedOfLight` 目录存在时使用 Gradle 复合构建。没有源码检出时，先在此仓库执行 `./gradlew publishToMavenLocal`，再由业务仓库按版本解析。当前没有预设公共发布仓库。

## Java API

公共契约位于 `org.unitego.seedoflight.api`。在 Mod 构造期间通过 `NeoForge.EVENT_BUS.addListener` 注册事件处理器。不要在静态初始化时取得其他 Mod 的物品或实体实例。

- `combat.EquipmentDamageEvent`：装备基础伤害已确定时，用 `apply(wearer, weapon, amount)` 统一结算一次。监听器可检查物品与穿戴者，调用 `setAmount` 调整结果。未安装任何联动时保留原值。
- `combat.CombatAttributes`：精神、灵魂、工作速度、成功率和四色承伤属性。保留已有 `lobecorp` 注册 ID。原 `CombatData`、`CombatMemory`、`CombatPolicy`、`ICombatant` 保留 Java 包名与 `combat_relations` 存档键。
- `containment.GatherAbnormalitiesEvent`：Java 扩展可注册工作档案。`collect()` 返回已安装提供者的快照，不要求安装任何内置内容包。
- `containment.GatherWorkRewardsEvent`：每次服务器资源重载重新收集。可注册 `WorkReward`，也可直接注册 Java 回调。`GatherBlueprintsEvent` 接收 `ResearchBlueprint`。Java 同类规则 ID 不可重复；同 ID 数据包覆盖 Java 默认值。
- `containment.WorkCompletedEvent.post(context, output)`：工作流程在服务端成功结算后调用一次。`output` 接收独立物品栈，调用方决定进背包或投递。`QueryBlueprintsEvent.lookup(server, species)` 在没有收容服务时返回空表。

```java
NeoForge.EVENT_BUS.addListener((GatherWorkRewardsEvent event) -> {
    var species = Identifier.parse("example:orchid");
    event.register(Identifier.parse("example:orchid_bonus"), species, (context, output) -> {
        if (context.positiveRatio() >= 0.8 && context.worker().isAlive()) {
            output.accept(new ItemStack(Items.AMETHYST_SHARD, 2));
        }
    });
});
```

示例使用 `net.minecraft.resources.Identifier`、`net.minecraft.world.item.ItemStack`、`net.minecraft.world.item.Items`、`net.neoforged.neoforge.common.NeoForge` 和 `org.unitego.seedoflight.api.containment.GatherWorkRewardsEvent`。不要跨重载持有旧服务器、实体或资源对象。

此版本为迁移阶段。旧整合项目依然提供完整战斗技能、动画和部分属性注册；本仓库尚不是它的全部运行时替代品。
