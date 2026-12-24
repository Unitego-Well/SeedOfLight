# 战斗与虚拟对象

[返回模组首页](../README.md)

## 阵营与指挥

`api.combat.CombatRelations.get(server)` 访问该服务器的阵营关系。`enemiesOf` 返回只读集合，敌对关系有方向，`sameGroup` 仅匹配非空组。`CombatParticipant` 允许实体声明自然友军和是否接受指挥，不要求实现旧战斗策略接口。`lobecorp:combat_relations` 继续使用原账本，不创建第二份数据。

生物可实现 `combat.CommandSkills`，在服务端 `commandSkills()` 提供至多 32 个不同 ID 的技能、是否需要敌方目标及剩余冷却刻数。`commandSkill(id, target)` 在执行时再次校验自身状态并返回是否成功，自身技能的 `target` 为自身。翻译键为 `entity_skill.<命名空间>.<路径>`。实体拥有技能状态与冷却，前置不要求收容或任何实体提供者存在。

## 属性与装备

- `combat.CombatAttributes`：精神、灵魂、工作速度、成功率和四色承伤属性。保留已有 `lobecorp` 注册 ID。原 `CombatData`、`CombatMemory`、`CombatPolicy`、`ICombatant` 保留 Java 包名与 `combat_relations` 存档键。
- `combat.EquipmentDamageEvent`：装备基础伤害已确定时，用 `apply(wearer, weapon, amount)` 统一结算一次。监听器可检查物品与穿戴者，调用 `setAmount` 调整结果。未安装任何联动时保留原值。

可取消的四色攻击使用 `CombatResources.prepare(target, attacker, amounts)`。返回的 `CombatHit` 记录命中时的倍率和固定防御，直接攻击调用 `hurt(level, source)`，已进入近战入伤事件时调用 `applyTo(event)`。同一次命中只能提交一次。入伤取消或未进入 Pre 时保留原有盾和资源余额，进入 Pre 后按当前余额提交，`lostResource()` 记录实际资源损失。纯资源攻击也经过取消检查，避免引入生命受伤动画和无敌帧。

`combat.CombatResources.resolve` 用于即时结算。三参数重载传入施加者。`combat.EquipmentComponents` 注册旧强化等级、来源 UUID、危险等级等原 ID；旧技能、通道、条件与待处理项以复合数据保留，保留字段不表示已运行旧版行为。旧宿主在场时不注册这些类型。

`api.virtue.Virtues` 读取四德的基础点与实际点，提供等级判定、加点和派生属性刷新。基础点由实体属性保存，入场、工作成长和魔镜轮换时用原修饰器 ID 刷新。勇气影响生命上限，谨慎影响理智上限，自律影响工作成功率、速度、挖掘和击退，正义影响移速、攻速和游泳速度。

`api.virtue.VirtueRequirements` 解析旧四德条件，支持评级、原值和有效值，以及上下限、区间、枚举值比较。`EquipmentComponents.REQUIREMENTS` 保留原有复合数据，业务按物品栈读取并校验。

## 资源与护盾

`CombatResources.balance(entity, resource)` 返回当前有符号余额，保留负理智。`fraction` 用于只接受非负值的比例显示。两者均不发起结算。`ResourceDamageEvent` 调整本次请求，`ResourceDamageEvent.Loss` 在余额写入后报告实际损失，恢复不会触发损失回调。正系数先乘后扣固定防御，零系数免疫，负系数跳过固定防御并恢复对应生命或资源。缺少上限属性时，精神按 0.5 倍、正灵魂按 1.5 倍折为生命伤害。上限为零的已有属性仍走资源路径。

安装 Jade 后，独立模式沿用 `lobecorp:entity_information` 提示，展示四色属性、理智和灵魂。实体可实现 `DangerRating.dangerRating()` 提供 1–5 的危险等级，0 表示未知。掉落物读取旧 `danger_level` 组件。Jade 为可选适配，业务模组无需依赖它。

`combat.CombatAttachments` 在独立模式保留旧 `lc_resources`、`resource_recovery`、`resource_break` 与 `lc_shields`。`CombatResources.resolve` 对已有余额按上限比例折算并写回，保留灵魂耗尽恢复期限。未使用旧附件的实体继续使用独立版持久数据，通过临时附件同步绝对余额。追踪者和玩家本人接收余额、耗尽标记、类型和灵魂生命惩罚比例。计时和额外存档字段只在服务端使用。理智可以降到负上限，触底时进入崩溃，恢复至零时解除。灵魂耗尽后恢复至全满才解除，溢出按最大生命与灵魂上限之比换算。`CombatAttributes.DAMAGE_TAKEN` 对应原总承伤倍率。

`CombatShields.effect(channel)` 返回原四色护盾效果，默认每级 10 点，新通道替换旧通道。`remaining` 只读有效余额。`CombatResources.resolve` 在资源与生命结算前扣除匹配的盾，不从效果等级反推旧存档剩余额度。普通伤害在 NeoForge 的伤害预处理末尾按物理、精神、侵蚀、灵魂依次扣盾。调用方将四色结算后的生命余量传给 `CombatShields.hurtResolved`，在近战事件内用 `CombatShields.setResolved`，避免重复吸收。

世界配置 `seed_of_light-server.toml` 的 `combat.shields` 支持 `enable_multi_shield`、`enable_shield_damage_immunity` 与 `shield_additional_value_per_level`，默认分别为关闭、关闭和 10。开启破盾保护时，对应盾池耗尽后免除该段溢出。

独立版沿用 `resource_break` 内的类型和耗尽标记，缺少类型时按首领、怪物和其他生物补齐。失神在恐慌期间限制攻击和技能，萎缩降低输出，躁动增加输出与承伤。业务在施放和命中前用 `ResourceBreaks.preventsCombat` 检查。终幕和残响分别按已损失灵魂占比的 10% 和 50% 削减生命上限，耗尽时增加承伤。首领耗尽后等待 30 秒，普通生物等待 60 秒。灵魂回满时解除耗尽，恢复生命上限时保留现有生命值。

新生非玩家生物的精神和灵魂基础上限各为首次入场时最大生命的 50%，随后再叠加四德。已有资源、读档与跨维度重入保留原上限，玩家沿用各 20 点的基础上限。

独立模式由服务端实体刻推进自然恢复。精神和灵魂各有恢复量、间隔和受损暂停属性，默认每 0.5 秒恢复 1 点加上限的 1%，首领比例为 5%。普通实体损失生命或受到资源伤害后，两项恢复默认暂停 10 秒。负理智停用自然恢复。灵魂另受耗尽截止刻约束，常规暂停与下一次恢复时间只在加载期间保留。读余额不会补算离线时间。

## 实体技能冷却

`EntitySkillCooldownClock.set` 设置剩余刻数，`remaining` 只读。`lobecorp:entity_skill_cooldowns` 沿用旧技能 ID 和剩余刻数，死亡复制。服务端按实体刻去重，加载间隔不补算，小数进度仅在当前加载期间有效。女皇和玩家拥有 `entity_skill_cooldown_speed` 属性，三级眩晕暂停冷却，前两级分别减速 25% 和 50%。

三级及以上眩晕取消物品使用、右键交互与挖掘，允许中止挖掘。服务端跳过生物 AI 决策并清空移动输入，保留重力、外部位移和原有 NoAI 设置。依赖 AI 推进的动作可实现 `Stun.Interruptible`，在强眩晕生效时释放运行状态。

## 虚拟对象与遗骸

每刻按创建顺序更新，父节点先于子节点。回调中添加的节点下一刻才首次执行，挂载点跟随父节点当刻的位姿。父节点在最后一刻结束时先清理子树，子节点不再执行。

局部变换和父节点世界位姿不变时，子节点复用之前计算的世界位姿，仍逐刻检查可用性、推进寿命并执行回调。父节点位置、旋转或缩放变化会沿子树传播。调用 `setLocal` 或 `moveTo` 会立即重算当前节点。

`api.virtual.VirtualSpace.of(level)` 取得服务端世界的临时对象容器。`spawn` 接受初始变换、寿命、可用性检查和每刻回调，返回的节点可以 `attach` 子节点。实体宿主用 `whilePresent`，区块或方块宿主用 `whileLoaded`，自行管理的世界对象可以直接提供可用性谓词。回调返回 `false`、宿主失效、寿命结束或 `close()` 都会释放子树。节点不写存档。

`track(type, range)` 在服务端世界刻末按距离与玩家追踪区块筛选，按登记顺序保留前 256 项。每位玩家首次进入或重新进入追踪范围时收到当刻快照，离开范围或节点移除时从列表移除，换维度时清空。服务端以该玩家上次下发的列表为准，直线运动每五刻校正，速度、类型、到期刻改变或位置偏离预测时立即更新。静止且状态不变时复用原列表。

装备的魔弹与爱憎星通过 `VirtualSpace.views(player)` 读取只读轨迹，按维度和到期刻筛选后用 `VirtualView.sample` 最多预测五刻。碰撞与结算由服务端执行。独立版使用玩家私有附件，旧宿主同装时由旧宿主管理虚拟实体。旧协议的自定义状态和一次性表现事件与该附件相互独立。

`combat.Remains.capture(level, mob)` 返回未加入世界的快照实体，调用方决定哪些生物死亡后需要保留以及何时 `level.addFreshEntity`。保留旧 `entity_corpse` 的 `OwnerEntity` 和 `HordeCleanupAt`，`snapshot()` 返回服务端数据副本。客户端只接收生物类型、缩放、同步字段和可见装备。收容在生物死亡离场且卵壳未接管时创建遗骸。按原生物站姿计算倒卧尺寸和生命上限，默认保留 2400 刻，调用方可用 `expireAt` 缩短期限。
