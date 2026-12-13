# 设施与工作 API

[返回模组首页](../README.md)

## 事件注册

公共契约位于 `org.unitego.seedoflight.api`。在 Mod 构造期间通过 `NeoForge.EVENT_BUS.addListener` 注册事件处理器。不要在静态初始化时取得其他 Mod 的物品或实体实例。

- `containment.GatherAbnormalitiesEvent`：Java 扩展可注册工作档案。`collect()` 返回已安装提供者的快照，不要求安装任何内置内容包。
- `containment.GatherWorkProgramsEvent`：通过 `register(species, program)` 提供工作偏好、产量和有序研究阶段。同 ID 的数据包可覆盖 Java 默认值。只有档案而没有工作方案的对象不会自动开始常规工作。
- `containment.WorkRisk`：`WorkProgram` 的可选第七个参数，原六参构造器默认无风险。`WorkIncidentEvent.Retaliation` 提供反击前的上下文、标本与四色数值，监听器可取消默认处理。`WorkIncidentEvent` 通知标本出逃或重新收容，实体提供方决定响应行为。
- `containment.FacilityService.find(server)`：在服务端线程取得可选的独立设施服务。未装 Containment 或由旧 `lobecorp` 持有设施时返回空。服务不可跨服务器复用；调用方保存设施 UUID，不要持久化 Java 服务对象。

工具方案独立于常规工作。向 `GatherToolProgramsEvent` 调用 `register(species, program)` 注册默认规则，`effect(id, mode, callback)` 提供效果。在主线程处理 `START`、`TICK`、`FINISH`、`EXPIRE`。瞬发只触发 `FINISH`。返回 `false` 表示拒绝该次操作。不要依赖过期回调清理永久状态，资源重载或玩家离线可能直接中断。`FacilityService.tool` 查询有效方案。

服务端在有效工作期间每 10 刻收集 `WorkModifiersEvent`，通过 `add(speed, success)` 按百分点相加。`ResourceDamageEvent` 在独立版理智与灵魂扣除前提供当前余额和待扣数值，负数代表恢复。二者不需要 Curios 或具体内容 Mod 即可订阅。

## 设施与挑战

`FacilityRules.Configure` 在独立设施规则重载时触发。用 `rules()` 读取当前默认值，`set(new FacilityRules(...))` 提供新的默认值，数据包优先。`EmployeeEquipmentEvent` 在主管潜行操作自己员工时触发，装备提供者成功处理后调用 `complete()`；其他监听器先检查 `handled()` 避免重复交换。

`FacilityRules.Incidents` 配置三鸟奖励、祝福人数、黑天鹅反击冷却与精神数值、融毁能源扣款。原九参数构造器仍可用，未指定的字段沿用默认值。

`ChallengeRules.Configure` 在独立收容重载时为 `MEMORY`、`TRACE`、`MIRROR` 和 `ORDEAL` 提供 Java 默认值。调用 `get(mode)` 读取、`set(mode, rules)` 替换。数据包按模式 ID 覆盖整条规则，运行中的挑战保留启动时的参数。

### 镇压与挑战掉落

在 `FacilityRules.Configure` 或 `ChallengeRules.Configure` 监听器中调用 `withLootTable` 返回规则副本，保留其他配置。`table` 是 `ResourceKey<LootTable>`，使用原版实体掉落上下文。指定表后不再发放默认碎片。

```java
var table = ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse("example:entities/bonus"));
NeoForge.EVENT_BUS.addListener((FacilityRules.Configure event) ->
        event.set(event.rules().withLootTable(table)));
NeoForge.EVENT_BUS.addListener((ChallengeRules.Configure event) -> {
    var mode = ChallengeRules.Mode.TRACE;
    event.set(mode, event.get(mode).withLootTable(table));
});
```

## 工作奖励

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

## 独立设施的调用顺序

在服务端使用 `org.unitego.seedoflight.api.containment` 包中的类型。以下示例注册一个新工作方案，不需要引用异想体或收容实现类：

```java
NeoForge.EVENT_BUS.addListener((GatherWorkProgramsEvent event) -> {
    var stage = new WorkProgram.Stage(Identifier.parse("example:observation"), 4,
            List.of(Identifier.parse("example:crystal")));
    event.register(Identifier.parse("example:orchid"), new WorkProgram(10,
            Map.of(Identifier.parse("example:study"), 0.75), List.of(stage), 1, 1, true));
});
```

1. `create(supervisor)` 建立设施，保存返回的 UUID。`beginShift(supervisor, facility, target)` 要求目标为正数。
2. `start(supervisor, worker, assignment, site)` 开始一个已通过站点检查的任务。`Assignment` 包含设施 UUID、单元 UUID、标本占用版本、物种 ID 和工作类型。`Site.validate` 由站点实现，必须校验实际房间、标本归属、占用版本、员工权限及距离。不能信任客户端上传的状态或直接传入恒真的回调。
3. `status` 读取进度。站点返回 `ACTIVE` 推进，`PAUSED` 保留，`LEFT` 结算已完成箱格但不发礼物，`INVALID` 取消。`cancel` 主动取消。服务负责投递，调用者不能再手动发布一次 `WorkCompletedEvent`。
4. `progress` 读取研究点和能源；`unlock` 依次解锁阶段；`settleShift` 达标后结算，`terminateShift` 按指定非负惩罚终止并保留研究进度。`available` 返回已解锁且物品有效的蓝图。将所选 ID 和对应的 `ResearchBlueprint` 原值传给 `manufacture`；重载导致配方变化时，须重新查询。
