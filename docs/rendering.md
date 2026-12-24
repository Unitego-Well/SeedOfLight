# 动画、碰撞与渲染

[返回模组首页](../README.md)

## HUD 与文字动画

`api.client.hud` 仅在客户端使用。把 `RectangleHudRenderer`、`TextHudRenderer` 和 `TextureHudRenderer` 加入 `ContainerHudRenderer`，在界面提取阶段调用根容器的 `render(graphics)`。布局支持自由、水平、垂直排列，锚点、间距、裁剪和自动尺寸。嵌套容器每次绘制只进行一遍布局，隐藏子项不占间距。`PixelAlignment` 只影响最终绘制坐标，不改写原始浮点位置。纹理区域以像素为单位，原始纹理和图集精灵使用不同入口。

`api.text.TextGlyphAnimation` 可在两端编解码。`TextGlyphKeyframe` 时间从零开始并严格递增，旋转以度为单位，允许完整转圈和镜像缩放。`sample` 按相对游戏刻采样，非有限时间返回单位变换。`TextRevealMode` 表示显露顺序。此接口不注册全局文字着色器，也不打开原生子窗口。

## 透明副窗口

客户端渲染线程通过 [SubWindow](../src/main/java/org/unitego/seedoflight/api/client/window/SubWindow.java) 创建图层。每个句柄代表一个逻辑图层，多个图层共享同一个桌面副窗。以下示例创建一个半透明面板，`panel` 应由调用方持有，演出或界面结束后调用 `panel.close()`。

```java
var panel = SubWindow.open(SubWindowOptions.gui(24, 24, 120, 60),
        context -> context.clear(0x80002040));
```

- `gui` 使用相对游戏内容区的 GUI 单位，`desktop` 使用绝对桌面坐标。`move`、`resize`、`setVisible` 调整图层。`close()` 可重复调用，已关闭的图层不能再次显示。退出世界时框架清理遗留图层。
- `SubWindow.layer(order, options, content)` 用于稀疏内容。`prepare` 计算可见越界区域，`draw` 按传入视口绘制，可能同一帧调用两次。动画按共享帧时钟推进，不在 `draw` 内推进。按 `order` 从小到大绘制，同序保留创建顺序。
- 窗口化时，允许浮动且鼠标穿透的越界图层按需共享一个透明副窗。首次实际越界才检查原生后端。全屏、最大化、平台不支持、原生呈现失败或同装旧宿主时只在游戏内合成。失焦或最小化时暂停。`mode()` 返回当前状态，`isVisible()` 只表示调用方是否请求显示。
- 默认 `test` 不创建原生窗口。Windows 下显式运行 `./gradlew -PoffscreenWindow=true test --tests '*Win32DrawableTest'` 可用隐藏窗口检查 WGL 上下文和帧缓冲恢复，不验证桌面可见效果。

## 骨骼与姿态

Rendering 归光之种。`api.animation.pose` 的 `LcSkeleton.parse`、`LcAnimationClip.parseAll`、`LcSkeletalPose` 提供骨架、动画采样与世界挂点计算，使用这些入口的消费者需提供 GeckoLib 5.5.3。玩家骨架解析在 `api.animation.player`，Molang 绑定在 `api.animation.adapter.geckolib`。不使用这些入口时不要求安装 GeckoLib。SDF 着色器通过 `#moj_import <seed_of_light:sdf_volume.glsl>` 引入，不需要旧宿主。

`api.animation.BoneChain` 接收从根关节到末端的连续骨骼名。`reach(pose, root, target)` 以世界目标对齐根关节后执行至多六轮 CCD，不伸长骨骼，保留误差更小的姿态。`tip` 取末端世界坐标，`touches` 以给定全宽扫掠两采样点间的轴对齐立方体。`WearableRenderer` 的可选第四参数在提取阶段采样局部骨骼，不将宿主或活模型留给提交阶段。

`api.animation.PlayerClips` 读取调用方提供的 `data/<命名空间>/animations/player/<动作集>.animation.json`，只编译声明的动作与左右手镜像。`Frame.heldBox` 根据原玩家骨架的持物挂点、根变换和偏移生成服务端碰撞姿态，`api.hitbox.HitboxSweep.prepare` 可用同一条轨迹检测多个目标。客户端在提取 `AvatarRenderState` 时设置 `PlayerPoses.FRAME` 可驱动第三人称肢体和对应物理手；未提供帧时不覆盖原版姿态。

`api.client.FirstPersonHands` 由调用方在 `EntityRenderersEvent.AddLayers` 时使用当前渲染上下文创建，资源重载时更新实例。在 `RenderHandEvent` 中仅对正在播放的动作调用 `submit`，使用独立的宽臂和细臂模型，复用第三人称 `FRAME` 与实际持物手校正。无帧、地图、瞄准、旁观、摄像机不匹配或事件已取消时不接管。

## 模型与穿戴

`api.client.GeoAssets` 通过同一个模型 ID 解析 GeckoLib 模型、动画与贴图。可覆写各资源选择方法实现变身，`GeoAssets.held` 提供手持模型渲染器。它不引用 Curios。

`api.client.WearableRenderer` 仅供安装 GeckoLib 与 Curios 的客户端调用，按指定模型和原版部位绘制穿戴物。前置使用 `compileOnly` 编译这一适配器，不在服务端、单装前置或单装收容时注册它，消费者自行声明第三方运行依赖。

## 空间与特效

`api.volume` 提供球、盒、胶囊、布尔组合、不可变位姿、距离查询与 GPU 打包。空间、动画、碰撞和群体渲染的正式实现位于本仓 `src/main/java`，回归位于 `src/test/java`，不再从旧宿主生成或覆盖。`SdfOutline` 缓存体积内的局部轮廓点。`api.client.CutRenderer.show` 先广播 `CutEvent`，监听器可通过 `submit(ISdfVolumeSubmitter)` 接管一次世界空间切割效果。没有接管者时光之种绘制内容模块指定的粒子轮廓。

`api.client.WorldEffects.play(id, placement, maxTicks)` 在客户端尝试启动世界坐标下的一次性原生 Photon 特效。缺少 Photon、资源或客户端世界时返回 `false`。需要提前收回时使用同参数的 `WorldEffects.start`。成功后持有本次播放的 `Playback`，调用 `scale` 更新缩放，调用 `release()` 进入释放段并保留尾粒子。重复释放、卸载后调用和旧句柄均不影响后续播放。未启动时返回 `null`。组件只在编译期引用 Photon 26.1.2.12、LDLib2 26.1.2.49，使用后端的客户端另需 KilaGraph 26.1.0.18。`CutRenderer.show` 的第四参数为特效 ID，优先使用已接管的 `CutEvent`，其次是指定的 Photon 资源，最后回退粒子轮廓。

## 群体渲染

可以在渲染线程调用 `HordeBatch.prepare()` 预热，返回 `false` 表示烘焙尚未完成，下一帧继续。`draw` 也会自动准备。同一资源代际的相同模型与动画配置共享 CPU 网格，各批次独立持有 GPU 资源。关闭最后一个使用者后释放对应网格，旧代际批次关闭时不会清除新代际数据。

`api.horde.HordeWave` 保存有限的折线路径、维度、宽度与生效时间。`api.client.horde.HordeBatch` 在安装 GeckoLib 时使用，构造参数为 `HordeVisualDefinition`。在 `AfterOpaqueFeatures` 中将可见路线、避让区域、当前模型视图矩阵与游戏刻交给 `draw`，返回提交的实例数。按模型分帧烘焙网格、复用动画纹理，模型重载后重建资源。离开世界或停止使用时在渲染线程 `close()`。仅负责原生管线下的视觉实例，不包含 AI、掉落和战斗判定。

`api.horde` 提供路线采样、高度和路线数据压缩。`api.client.horde` 提供群体时钟、潮流投影、批次顶点布局、姿态索引、数据纹理和分裂圆表。`HordeSplitState.updateCircles(regions, origin, ticks)` 只更新 CPU 快照；`update` 同时上传 GPU，须在渲染线程调用。管线绑定 `view()` 时读取 `count()`，每个圆占五个字。使用完成关闭实例，使用 `HordePoseCache` 的客户端在释放资源时调用 `clear()`。着色器头为 `seed_of_light:horde_data.glsl` 和 `seed_of_light:horde_split.glsl`。这组 API 不注册遭遇、不自动提交群体绘制。
