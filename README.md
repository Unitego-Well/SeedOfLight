# 光之种 Lib · Seed of Light

Minecraft 26.1.2，NeoForge 26.1.2.130，JDK 25。Mod ID 为 `seed_of_light`，发布坐标 `org.unitego:SeedOfLight:0.1.8`。无其他业务 Mod 前置。

使用 `./gradlew classes test` 编译与测试，`runClient`、`runServer` 为独立开发入口。消费项目默认在同级 `SeedOfLight` 目录存在时使用 Gradle 复合构建。没有源码检出时，先在此仓库执行 `./gradlew publishToMavenLocal`，再由业务仓库按版本解析。当前没有预设公共发布仓库。

## Java API

`api.virtual.VirtualSpace.of(level)` 取得服务端世界的临时对象容器。`spawn` 接受初始变换、寿命、可用性检查和每刻回调，返回的节点可以 `attach` 子节点。实体宿主用 `whilePresent`，区块或方块宿主用 `whileLoaded`，自行管理的世界对象可以直接提供可用性谓词。回调返回 `false`、宿主失效、寿命结束或 `close()` 都会释放子树。节点不写存档。`track(type, range)` 只发布位置和速度，客户端从 `VirtualSpace.views(player)` 读取私有视图，最多预测五刻；没有客户端回传结算路径。

`api.combat.CombatRelations.get(server)` 访问该服务器的阵营关系。`enemiesOf` 返回只读集合，敌对关系有方向，`sameGroup` 仅匹配非空组。`CombatParticipant` 允许实体声明自然友军和是否接受指挥，不要求实现旧战斗策略接口。`lobecorp:combat_relations` 继续使用原账本，不创建第二份数据。

`api.animation.PlayerClips` 读取调用方提供的 `data/<命名空间>/animations/player/<动作集>.animation.json`，只编译声明的动作与左右手镜像。`Frame.heldBox` 根据原玩家骨架的持物挂点、根变换和偏移生成服务端碰撞姿态，`api.hitbox.HitboxSweep.prepare` 可用同一条轨迹检测多个目标。客户端在提取 `AvatarRenderState` 时设置 `PlayerPoses.FRAME` 可驱动第三人称肢体和对应物理手；未提供帧时不覆盖原版姿态。

`api.client.FirstPersonHands` 由调用方在 `EntityRenderersEvent.AddLayers` 时使用当前渲染上下文创建，资源重载时更新实例。在 `RenderHandEvent` 中仅对正在播放的动作调用 `submit`，使用独立的宽臂和细臂模型，复用第三人称 `FRAME` 与实际持物手校正。无帧、地图、瞄准、旁观、摄像机不匹配或事件已取消时不接管。

`api.horde.HordeWave` 保存有限的折线路径、维度、宽度与生效时间。`api.client.horde.HordeBatch` 在安装 GeckoLib 时使用，构造参数为 `HordeVisualDefinition`。在 `AfterOpaqueFeatures` 中将可见路线、避让区域、当前模型视图矩阵与游戏刻交给 `draw`，返回提交的实例数。按模型分帧烘焙网格、复用动画纹理，模型重载后重建资源。离开世界或停止使用时在渲染线程 `close()`。仅负责原生管线下的视觉实例，不包含 AI、掉落和战斗判定。

`api.horde` 提供路线采样、高度和路线数据压缩。`api.client.horde` 提供群体时钟、潮流投影、批次顶点布局、姿态索引、数据纹理和分裂圆表。`HordeSplitState.updateCircles(regions, origin, ticks)` 只更新 CPU 快照；`update` 同时上传 GPU，须在渲染线程调用。管线绑定 `view()` 时读取 `count()`，每个圆占五个字。使用完成关闭实例，使用 `HordePoseCache` 的客户端在释放资源时调用 `clear()`。着色器头为 `seed_of_light:horde_data.glsl` 和 `seed_of_light:horde_split.glsl`。这组 API 不注册遭遇、不自动提交群体绘制。

Rendering 归光之种。`api.animation.pose` 的 `LcSkeleton.parse`、`LcAnimationClip.parseAll`、`LcSkeletalPose` 提供骨架、动画采样与世界挂点计算，使用这些入口的消费者需提供 GeckoLib 5.5.3。玩家骨架解析在 `api.animation.player`，Molang 绑定在 `api.animation.adapter.geckolib`。不使用这些入口时不要求安装 GeckoLib。SDF 着色器通过 `#moj_import <seed_of_light:sdf_volume.glsl>` 引入，不需要旧宿主。

`api.animation.BoneChain` 接收从根关节到末端的连续骨骼名。`reach(pose, root, target)` 以世界目标对齐根关节后执行至多六轮 CCD，不伸长骨骼，保留误差更小的姿态。`tip` 取末端世界坐标，`touches` 以给定全宽扫掠两采样点间的轴对齐立方体。`WearableRenderer` 的可选第四参数在提取阶段采样局部骨骼，不将宿主或活模型留给提交阶段。

`FacilityRules.Incidents` 配置三鸟奖励、祝福人数、黑天鹅反击冷却与精神数值、融毁能源扣款。原九参数构造器仍可用，未指定的字段沿用默认值。

`api.client.GeoAssets` 通过同一个模型 ID 解析 GeckoLib 模型、动画与贴图。可覆写各资源选择方法实现变身，`GeoAssets.held` 提供手持模型渲染器。它不引用 Curios。

`api.client.WorldEffects.play(id, placement, maxTicks)` 在客户端尝试启动世界坐标下的一次性原生 Photon 特效。缺少 Photon、资源或客户端世界时返回 `false`。组件只在编译期引用 Photon 26.1.2.12、LDLib2 26.1.2.49，使用后端的客户端另需 KilaGraph 26.1.0.18。`CutRenderer.show` 的第四参数为特效 ID，优先使用已接管的 `CutEvent`，其次是指定的 Photon 资源，最后回退粒子轮廓。

`api.volume` 提供球、盒、胶囊、布尔组合、不可变位姿、距离查询与 GPU 打包。空间、动画、碰撞和群体渲染的正式实现位于本仓 `src/main/java`，回归位于 `src/test/java`，不再从旧宿主生成或覆盖。`SdfOutline` 缓存体积内的局部轮廓点。`api.client.CutRenderer.show` 先广播 `CutEvent`，监听器可通过 `submit(ISdfVolumeSubmitter)` 接管一次世界空间切割效果。没有接管者时光之种绘制内容模块指定的粒子轮廓。

`ChallengeRules.Configure` 在独立收容重载时为 `MEMORY`、`TRACE`、`MIRROR` 和 `ORDEAL` 提供 Java 默认值。调用 `get(mode)` 读取、`set(mode, rules)` 替换。数据包按模式 ID 覆盖整条规则，运行中的挑战保留启动时的参数。

生物可实现 `combat.CommandSkills`，在服务端 `commandSkills()` 提供至多 32 个不同 ID 的技能、是否需要敌方目标及剩余冷却刻数。`commandSkill(id, target)` 在执行时再次校验自身状态并返回是否成功，自身技能的 `target` 为自身。翻译键为 `entity_skill.<命名空间>.<路径>`。实体拥有技能状态与冷却，前置不要求收容或任何实体提供者存在。

`combat.Remains.capture(level, mob)` 返回未加入世界的快照实体，调用方决定哪些生物死亡后需要保留以及何时 `level.addFreshEntity`。保留旧 `entity_corpse` 的 `OwnerEntity` 和 `HordeCleanupAt`，`snapshot()` 返回服务端数据副本。客户端只接收生物类型、缩放、同步字段和可见装备。不自动为所有生物创建快照，不会自动复活原生物。

`combat.CombatAttachments` 在独立模式保留旧 `lc_resources`、`resource_recovery`、`resource_break` 与 `lc_shields`。`CombatResources.resolve` 对已有余额按上限比例折算并写回，保留灵魂耗尽恢复期限。未使用旧附件的实体继续使用独立版持久数据。理智可以降到负上限，触底时进入崩溃，恢复至零时解除。灵魂耗尽后恢复至全满才解除，溢出按最大生命与灵魂上限之比换算。`CombatAttributes.DAMAGE_TAKEN` 对应原总承伤倍率。

`CombatShields.effect(channel)` 返回原四色护盾效果，默认每级 10 点，新通道替换旧通道。`remaining` 只读有效余额。`CombatResources.resolve` 在资源与生命结算前扣除匹配的盾，不从效果等级反推旧存档剩余额度。此入口只处理显式四色结算，不二次拦截已结算的原版伤害；尚未覆盖旧版全部无色攻击、恐慌 AI 与角色专属灵魂惩罚。

`FacilityRules.Configure` 在独立设施规则重载时触发。用 `rules()` 读取当前默认值，`set(new FacilityRules(...))` 提供新的默认值，数据包优先。`EmployeeEquipmentEvent` 在主管潜行操作自己员工时触发，装备提供者成功处理后调用 `complete()`；其他监听器先检查 `handled()` 避免重复交换。

`combat.CombatResources.resolve` 处理独立版工作反击和技能的四色倍率、精神与灵魂扣除，返回仍须结算的生命伤害。`combat.EquipmentComponents` 注册旧强化等级、来源 UUID、危险等级等原 ID；旧技能、通道、条件与待处理项以复合数据保留，保留字段不表示已运行旧版行为。旧宿主在场时不注册这些类型。

`api.client.WearableRenderer` 仅供安装 GeckoLib 与 Curios 的客户端调用，按指定模型和原版部位绘制穿戴物。前置使用 `compileOnly` 编译这一适配器，不在服务端、单装前置或单装收容时注册它，消费者自行声明第三方运行依赖。

服务端在有效工作期间每 10 刻收集 `WorkModifiersEvent`，通过 `add(speed, success)` 按百分点相加。`ResourceDamageEvent` 在独立版理智与灵魂扣除前提供当前余额和待扣数值，负数代表恢复。二者不需要 Curios 或具体内容 Mod 即可订阅。

工具方案独立于常规工作。向 `GatherToolProgramsEvent` 调用 `register(species, program)` 注册默认规则，`effect(id, mode, callback)` 提供效果。在主线程处理 `START`、`TICK`、`FINISH`、`EXPIRE`。瞬发只触发 `FINISH`。返回 `false` 表示拒绝该次操作。不要依赖过期回调清理永久状态，资源重载或玩家离线可能直接中断。`FacilityService.tool` 查询有效方案。

公共契约位于 `org.unitego.seedoflight.api`。在 Mod 构造期间通过 `NeoForge.EVENT_BUS.addListener` 注册事件处理器。不要在静态初始化时取得其他 Mod 的物品或实体实例。

- `combat.EquipmentDamageEvent`：装备基础伤害已确定时，用 `apply(wearer, weapon, amount)` 统一结算一次。监听器可检查物品与穿戴者，调用 `setAmount` 调整结果。未安装任何联动时保留原值。
- `combat.CombatAttributes`：精神、灵魂、工作速度、成功率和四色承伤属性。保留已有 `lobecorp` 注册 ID。原 `CombatData`、`CombatMemory`、`CombatPolicy`、`ICombatant` 保留 Java 包名与 `combat_relations` 存档键。
- `containment.GatherAbnormalitiesEvent`：Java 扩展可注册工作档案。`collect()` 返回已安装提供者的快照，不要求安装任何内置内容包。
- `containment.GatherWorkProgramsEvent`：通过 `register(species, program)` 提供工作偏好、产量和有序研究阶段。同 ID 的数据包可覆盖 Java 默认值。只有档案而没有工作方案的对象不会自动开始常规工作。
- `containment.WorkRisk`：`WorkProgram` 的可选第七个参数，原六参构造器默认无风险。`WorkIncidentEvent.Retaliation` 提供反击前的上下文、标本与四色数值，监听器可取消默认处理。`WorkIncidentEvent` 通知标本出逃或重新收容，实体提供方决定响应行为。
- `containment.FacilityService.find(server)`：在服务端线程取得可选的独立设施服务。未装 Containment 或由旧 `lobecorp` 持有设施时返回空。服务不可跨服务器复用；调用方保存设施 UUID，不要持久化 Java 服务对象。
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

此版本为迁移阶段。旧整合项目依然提供完整战斗技能、动画和部分属性注册；本仓库尚不是它的全部运行时替代品。
