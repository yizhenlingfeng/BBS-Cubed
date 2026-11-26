# BBS Cubed 2.8 适配计划表

MC 1.20.1 的 BBS 2.8 迁移已通过构建、链接审计和客户端启动，逐功能验收仍在进行。MC 1.20.4 和 1.21.11 继续使用已验证构建的 BBS 2.7，取得各自的 BBS 2.8 jar 后再复核。功能去留与删除条件见 [BBS Cubed 2.8 功能删除表](BBS28_功能删除表.md)。

## 适配使用的 Skills

| Skill | 使用时机 | 工作内容 |
| --- | --- | --- |
| `bbs-addon-27-to-28` | 开始实施 A01–A17 前加载，迁移及发布验收时复用。 | 用 `bbs_api_diff.py` 对照 2.7 与 2.8 的接口，用 `scan_sources.py` 定位旧源码引用，用 `scan_addon.py` 复查最终 Cubed jar。结合各目标的实际 BBS 源码和 Mixin 注册，核对接口迁移、旧数据读取和重复实现的删除条件。 |
| `minecraft-fabric-mod` | A01–A03 及 A11–A12 的 Fabric 打包、织入和客户端验证。 | 核对 `fabric.mod.json`、Loom 映射、源码集、Mixin 与访问拓宽，检查 remap 后的产物能否在对应游戏版本加载。 |
| `minecraft-java-build` | A01、A03 的构建基线确认及发布前的逐版本构建。 | 核对 1.20.x 的 Java 17、1.21.11 的 Java 21 及 Gradle Wrapper。分开执行各目标的构建任务，排查工具链和依赖解析问题。 |

按 [项目规则 R1](../PROJECT-CARDS.md#bbs-适配基线) 核对每个目标的编译和运行 jar。构建任务与映射以当前仓库配置为准。

## 版本与审计基线

| MC 目标 | 当前编译与运行依赖 | 2.8 基线及实施验证 |
| --- | --- | --- |
| **1.20.1** | BBS 2.7。Java 17。现有包覆盖 1.20.1–1.20.4。 [2.7 编译 jar](../libs/archive/bbs-2.7/bbs-2.7-1.20.1-zh_CN.jar) | 已接入本机 BBS 2.8 样本，使用 `-Pbbs_version=2.8` 选择迁移构建。构建与启动命令见下文。 [2.8 源码](../../bbs-fs-dev-1.20.1/ADDONS.md) · [本机 2.8 jar](../../bbs-fs-dev-1.20.1/build/libs/bbs-2.8-1.20.1.jar) |
| **1.20.4** | BBS 2.7。Java 17。与 1.20.1 共用部分源码及发布包。 [2.7 编译 jar](../libs/archive/bbs-2.7/bbs-2.7-1.20.4.jar) | 待取得该 MC 目标的 2.8 基线并复查版本差异。执行 `.\gradlew.bat -Pmc_version=1.20.4 build` 和 `.\gradlew.bat runClient1204`。以最终声称兼容的 jar 再做一次 1.20.4 加载与功能回归。 |
| **1.21.11** | BBS 2.7。Java 21。模型提交、材质、粒子和视频等有版本专属实现。 [2.7 编译 jar](../libs/bbs-2.7-1.21.11.jar) | 待取得该 MC 目标的 2.8 基线。按实际源码和映射核对共享接口及专属渲染，执行 `.\gradlew.bat build12111` 和 `.\gradlew.bat runClient12111`。 |

三个构建目标分开运行。默认选择 BBS 2.7，继续独立核对 `modCompileOnly` 的编译依赖与 `run/<mc>/mods` 的实际运行依赖。 [版本配置](../gradle.properties) · [构建脚本](../build.gradle) · [Fabric 元数据](../src/main/resources/fabric.mod.json)

1.20.1 的 BBS 2.8 开发客户端可从 IntelliJ 的 [Minecraft Client 1.20.1 (BBS 2.8) 配置](../.run/Minecraft_Client_1_20_1_BBS_2_8.run.xml) 启动。IDE 与命令行共用独立的 Gradle 项目缓存，避免 2.7 构建按同名任务的旧记录清理 2.8 类文件。

```powershell
.\gradlew.bat --project-cache-dir .gradle/bbs2.8 "-Pbbs_version=2.8" "-Pmc_version=1.20.1" build
.\gradlew.bat --project-cache-dir .gradle/bbs2.8 "-Pbbs_version=2.8" "-Pmc_version=1.20.1" runClient
```

`bbs28_jar_1.20.1` 指向下表的样本，构建时检查 SHA-256。样本在其它目录时可通过同名 Gradle 属性指定路径。Loom 将同一 jar 用作编译和开发运行依赖，开发客户端使用 `run/1.20.1-bbs2.8`，产物写入 `build/1.20.1-bbs2.8`。产物限定 MC `1.20.1` 和 BBS `2.8-1.20.1`，启动时检查 Addon API ≥ 3。

以 `e80ebb1` 的工作树源码和已有 1.20.1 Cubed 3.7 jar 做迁移预检。字节码链接对照发现 **60 条 2.8 新失配引用、6 条在 2.7 基线内已无法解析的引用、0 条未分类**。同一成员可能被多个类引用。后续另查注册 Mixin 的目标、成员及注解，覆盖 **7 份配置、265 条注册、其中 242 条指向 BBS**，定位 **26 个含已知旧目标失配的 Mixin 类**。有直接代码引用的 Mixin 可能同时出现在两份统计中。这组数字用于对照下方的迁移后验证结果。 [静态审计复现](#静态审计复现) · [已知 Mixin 断点索引](#已知-mixin-断点索引)

## 依赖、注册与构建

| 项 | 现状与接口 | 适配及清理 | 验收 |
| --- | --- | --- | --- |
| **A01 版本门槛** | `BBSApi.VERSION` 从 2 变为 3。上游的 API 版本是最低版本门槛，声明 2 可能仍通过 2.8 的守卫。 | 每个已验证的 MC 目标固定对应 2.8 编译和运行产物，更新发布元数据及 addon 的最低 API 检查。若仍发布 2.7 产物，隔离其依赖、注册和旧入口。 | 日志能确认加载的 BBS/Cubed 版本与预期一致。升级包在其声明的组合正常启动，在旧组合有清楚的拒绝信息。 [BBS API 文档](../../bbs-fs-dev-1.20.1/ADDONS.md) · [版本配置](../gradle.properties) |
| **A02 Addon 注册及存档 ID** | Cubed 通过 `BBSPlusPlusAddon` 注册 `bbs:hotbar`、`bbs:cinematic`、`bbs:replay`、`bbs:fluid`、`bbs:aaa_particle`、`bbs:item_spray` 和 `aaa_effect`，另有渲染 overlay、表单修改器和客户端 UI/关键帧工厂。 | 沿用上游 Addon 事件、注册表和现有 ID。梳理各注册的阶段及开关所有权。有 ID 冲突时按现有兼容策略处理，仅在确定要改名时增加加载前别名。2.8 的 Addons 窗口、模型网格替换、剪辑列及风能力按实际接入点复用。 | 开发环境和最终 jar 内的注册各执行一次，旧影片、表单、关键帧和第三方同 ID 情形均能按预期加载。 [Cubed 注册入口](../src/main/java/gbeic/bbsplusplus/BBSPlusPlusAddon.java#L35) · [上游 Addon 入口](../../bbs-fs-dev-1.20.1/ADDONS.md) |
| **A03 版本边界与织入** | `build.gradle` 过滤共享、1.20.x、1.21.11 的源码、Mixin 配置及访问拓宽。存在访问器、Invoker、软依赖和 `require = 0` 的关键路径。 | 逐版本检查最终 jar 的 Mixin JSON、refmap、目标映射、方法描述符、字段类型、注入点与处理器形参。重新核对生成的 access widener 和可选依赖探测、反射路径。随旧代码删除其注册与仅由它使用的访问拓宽。 | 在实际加载的 jar 上试出每个关键注入的行为，尤其是可静默跳过的路径。无失效目标、注入警告或意外生效的跨版本配置。 [源码与资源过滤](../build.gradle#L216) · [Mixin 断点索引](#已知-mixin-断点索引) |

本轮核对了两份 1.20.1 BBS jar 的 Addon API 版本、`getFactoryCameraClips()` 的返回描述符和 `RegisterSettingsEvent` 的派发顺序。Cubed 沿用现有剪辑与表单注册顺序和 ID。历史 Cubed jar 中 7 份 Mixin 配置及其 265 条注册均有对应类文件，配置未声明 refmap，访问拓宽文件仅有 `v2 intermediary` 标头。共享与 1.20.x 源码扫描合计 35 条候选，仍须按后续条目结合编译和织入复核。

| 本轮验证 | 结果 |
| --- | --- |
| 1.20.1 / 1.20.4 默认 BBS 2.7 构建 | 两个目标分别构建成功，各通过 164 项测试。每个发布包的 264 条 Mixin 注册均有类文件。 |
| 1.21.11 默认 BBS 2.7 构建 | 构建成功，36 项测试通过。发布包的 245 条 Mixin 注册均有类文件。现有的 `renderArmor`、`renderItems`、`renderModel`、`renderHybrid` remap 警告仍需结合客户端复核。 |
| 1.20.1 / BBS 2.8 构建基线 | 生成的元数据限定 MC 1.20.1、BBS 2.8-1.20.1 和 Addon API ≥ 3。错误 MC 版本和 SHA-256 不匹配的 jar 均被 Gradle 拒绝。 |
| 1.20.1 / BBS 2.8 完整构建 | `build` 和 164 项测试通过。发布包有 7 份配置、263 条 Mixin 注册，均有类文件。普通字节码链接扫描发现 0 条 2.8 新失配，另有 6 条历史外部继承引用。 |
| 1.20.1 / BBS 2.8 运行 | 开发客户端以固定的 2.8 依赖启动，注册原有剪辑、表单和特效 ID，进入单人世界并打开设置面板。运行探针成功加载 164 个 BBS Mixin 目标。使用独立 Gradle 项目缓存后，运行 2.7 构建不会清理正在使用的 2.8 类文件，单人世界可进入并重新打开。逐操作验证仍按 A04–A17 执行。 |
| 1.20.1 / BBS 2.8 旧数据 | 旧影片样本含 1 条回放与 1 个摄像机剪辑，读取、另存到临时文件、重读后数据一致。合成样本的旧主手和第 3 槽物品、变换关键帧通过迁移和往返。不同槽位交错打键时，按新版快捷栏关键帧时间采样旧变换，非线性关键帧之间的插值仍可能有差异。 |
| 1.20.1 / BBS 2.8 世界曲线 | Iris 1.7.6 与 Sodium 0.5.13 安装时，通过世界影片开关、亮度、天气、太阳水平角和合成 shader 参数恢复检查。实际光影包切换、渲染和 Premiere 视频导出仍待专项验收。 |

## 界面与编辑器

| 项 | 现有失配 | 2.8 对齐动作 | 验收及清理 |
| --- | --- | --- | --- |
| **A04 输入、功能面板和标题** | 1.20.x 合计 7 个文件、12 个 `UIPromptOverlayPanel` 构造。`UIOverlay.addOverlay` 的 `(int,float)`、`(float,float)`、`(int,int)` 尺寸重载消失。`CAMERA_PANELS_PICK_KEY` 有两处旧引用，`FILM_REPLAY_CONTEXT_CLEAR_IK` 有一处。 | 文字输入使用 `UIPromptPopup`，尺寸设在面板布局上后调 `UIOverlay.addOverlay(context, panel)`。按新宿主安放 `UIOverlayUndoHistoryMixin`。替换为含义一致的本体键或 Cubed 自有键。保留仍存在且使用正确的确认 Overlay。 | 跨影片库、回放、预设、模型分类、粒子、效果、导出面板检查尺寸、焦点、回调、提交、取消与撤销。逐引用删除失效描述符与旧语言常量。 [上游 Overlay](../../bbs-fs-dev-1.20.1/src/client/java/mchorse/bbs_mod/ui/framework/elements/overlay/UIOverlay.java#L39) · [调用点](#界面调用点) |
| **A05 关键帧工厂、轨道与属性面板** | `UIKeyframeFactory(Keyframe, UIKeyframes)`、`IUIKeyframeGraph.getSheet(int)`、`IUIKeyframeGraph.setValue(Object, boolean)`、`UIKeyframeEditor.pickKeyframe` 已失配。涉及 UV、Link、PoseTransform、Model/Morph 工厂和 Inspector、轨道右键菜单。 | 初始化、选择与标题使用 `UITrackValue` / `UIKeyframeParameters`。采用 `edit(...)`、`setValue(value, before)`。命中检测传真实 `mouseX, mouseY`，按轨道 ID 取 sheet 时用对应重载。属性面板监听 `refreshSelection()` 及新选择更新顺序。 | 单选、多选、自动补键、预览值、撤销、无选中项、轨道折叠、两个 Editor 切换均正确。删除旧构造、图表写值注入与选择桥。 [工厂](../../bbs-fs-dev-1.20.1/src/client/java/mchorse/bbs_mod/ui/framework/elements/input/keyframes/factories/UIKeyframeFactory.java) · [轨道写值](../../bbs-fs-dev-1.20.1/src/client/java/mchorse/bbs_mod/ui/framework/elements/input/keyframes/UITrackValue.java#L91) |
| **A06 Rig、约束、预设和调试** | 旧 IK、物理、约束面板与 `bonePresets` 入口被替换。快照依赖 `FormBone.joint`、`JointDoF`、`ValueJointDoF`。旧肢体点选与 `BBSSettings.ikDebug` 引用失配。 | 将 Cubed 分组与自动保存接到 Rig 分区和 `RigPresets`。核对 `ValueBones`、`FormBone.constraints`、旧 IK、Physics、Limits 的具体转换，复用上游 `ModelForm.fromData` 对旧数据的处理。Rig 句柄、肢体点选和“隐藏 IK”按各自范围适配。复查旧循环目标绕过注入与新 IK 求解保护。 | 旧三类预设和模型既能读也能修改、另存、重开。当前选中的预设独立自动保存。覆盖空骨骼、骨骼重命名、普通和循环 IK 链、风、约束以及调试可见性。原生已覆盖的 IO、旧面板、旧快照成员与旧调试钩子退出。 [快照](../src/main/java-bbs28/gbeic/bbsplusplus/client/ui/presets/ModelPresetSnapshot.java) · [上游 Rig 预设](../../bbs-fs-dev-1.20.1/src/client/java/mchorse/bbs_mod/cubic/rig/RigPresets.java#L118) |
| **A07 Pose、动画态及骨骼轨道** | `UIPoseKeyframeFactory.getKeyframe()`、`UIPoseFactoryEditor.keyframe / apply(...)`、`UIPoseTransforms.apply(...) / applyBones` 与 `ModelForm.boneTracks` 旧用法失配。 | Pose 预设、选择、镜像和参数刷走新轨道值编辑。核对骨骼轨道的显示条件与上游 `BONES` 分类，对齐 `AnimationStateEditorSupport`、`AnimationStateLayoutSupport`、“清除 IK”及旧 Spline 轨道载入。在新编辑入口保留骨骼遮罩与跳帧语义。 | 旧 Pose/动画态、带骨骼轨道影片可切换和保存。多选、空选择、镜像、局部应用及清除操作正确，停用旧字段 Accessor 和旧签名重载。 [动画态编辑](../src/main/java-bbs28/gbeic/bbsplusplus/ui/forms/AnimationStateEditorSupport.java) · [上游 Pose 编辑](../../bbs-fs-dev-1.20.1/src/client/java/mchorse/bbs_mod/ui/framework/elements/input/keyframes/factories/UIPoseKeyframeFactory.java) |
| **A08 剪辑工厂、所有者与嵌入时间轴** | `UIClips.factory` 改用 `ClipFactory`，Cubed 的 Invoker 仍取 `IFactory`。`UIClipsPanel.filmPanel` 被 `IUIClipsOwner` 取代。`UIFilmKeyframes(IUIClipsDelegate, Consumer)` 的选择回调签名改变。 | 使用 2.8 的 `ClipFactory`、owner/delegate 和 `UIFilmKeyframes(IUIClipsDelegate, Runnable)`。`UIReplayKeyframeEmbedHelper` 通过实际影片委托及嵌入视图接入，Hotbar/Cinematic 显式同步选择与编辑数据。核对 CML 的插入调用和剪辑列。`BBSMod` 的旧 `MapFactory` 注册桥仍存在，统一一条注册链。 | 加载旧 Hotbar/Cinematic/Replay 剪辑，增删、拖放、跨列、切换影片或独立面板、嵌入轨道和 CML 导入。验证剪辑时钟、轨道切换、回调次数及相同 ID 行为后移除旧 Invoker/字段访问。 [上游工厂](../../bbs-fs-dev-1.20.1/src/main/java/mchorse/bbs_mod/BBSMod.java#L398) · [剪辑面板](../../bbs-fs-dev-1.20.1/src/client/java/mchorse/bbs_mod/ui/film/UIClipsPanel.java) |
| **A09 回放、快捷栏与装备轨道** | `ReplayKeyframes.hotbar` 从每槽列表变为 `KeyframeChannel<Hotbar>`。`EquipmentTransformRuntime` 和 `ActionPlayerMixin` 仍直接遍历旧列表。 | 通过 `getHotbar(tick)`、选槽及 `getMainHandStack(float tick)` 等新播放接口恢复主手、其他槽和 Cubed 自有装备变换。核对 `applyEquipment`、回放覆盖顺序及 ID/时间相容性。 | 旧录制加载后逐帧核对槽位切换、空槽、副手、护甲、装备姿态、播放/拖动/循环与演员切换。删除 2.8 产物里的旧列表访问。 [Cubed 装备变换](../src/main/java-bbs28/gbeic/bbsplusplus/keyframes/EquipmentTransformRuntime.java) · [上游回放轨道](../../bbs-fs-dev-1.20.1/src/main/java/mchorse/bbs_mod/film/replays/ReplayKeyframes.java#L128) |

### 界面调用点

- 文本输入共 12 处。视频预设 2 处，影片库 3 处，回放分组、数据右键、动画导出各 1 处，模型分类侧栏 3 处，1.20.x 粒子文件控件 1 处。 [视频预设](../src/main/java/gbeic/bbsplusplus/client/settings/UIVideoSettingsPresetsOverlayPanel.java) · [影片库](../src/main/java/gbeic/bbsplusplus/client/ui/film/FilmLibrarySupport.java) · [模型分类](../src/main/java/gbeic/bbsplusplus/ui/morphing/UIBBSPPCategorySidebar.java) · [粒子文件控件](../src/main/java-1.20.x/gbeic/bbsplusplus/ui/particles/ParticleEditorFileControls.java)
- 带尺寸的 Overlay 调用覆盖 `VideoSettingsPresets`、`UIEffectPicker`、`UICurveClipMixin`、`UIOverlayUndoHistoryMixin`、`UIKeyframesExportMenuMixin`、`UIParticleSchemePanelMixin`、`UIReplaysEditorMixin`、`PremiereExportActions`、`UIBBSPPCategoryHome.CategoryCard`、`ParticleEditorFileControls`。对这些调用和新表单路径统一检查面板容器、撤销所有权与尺寸计算。 [Overlay 撤销](../src/main/java-bbs28/gbeic/bbsplusplus/mixin/UIOverlayUndoHistoryMixin.java) · [效果选择](../src/main/java/gbeic/bbsplusplus/client/ui/utils/UIEffectPicker.java)

## 动画、渲染与版本专属实现

| 项 | 现有失配或待复核项 | 2.8 对齐动作 | 验收及清理 |
| --- | --- | --- | --- |
| **A10 动画采样与循环** | `IModel.apply(...)` 新增第七参 `looping`。`CubicModelAnimator.interpolateList(...)` 末参数也新增 `boolean looping`。涉及动画文件同步、BOBJ/Cubic 的加性动作采样及 Molang。 | 传递实际动作循环语义。将两种渲染模型的采样适配到同一语义，复查 `ActionPlayback.apply / postApply`、叠加与初始姿态、导出的 `CubicRenderer.PivotFrame` 及共享表达式上下文。 | 普通、循环、过渡、不同权重和没有通道时的 Cubic/BOBJ 烘焙导出一致。覆盖换源、取消和重试。删除旧六参数调用与失效注入。 [动画同步](../src/main/java/gbeic/bbsplusplus/ui/forms/AnimationFileAutoSyncSupport.java#L379) · [IModel](../../bbs-fs-dev-1.20.1/src/main/java/mchorse/bbs_mod/cubic/IModel.java#L67) |
| **A11 模型提交、UV、材质与 Morph** | 已核实的 1.20.1 基线中，`ModelInstance.render` 多出 `ModelMeshReplacement`。`renderHybrid` 由旧焊接列表改为 `WeldMesh`、`ModelMeshReplacement`、`CarrierClip`。`drawVaoGroups`、`captureOnly` 和原有 CPU `drawImmediate` 注入位置失配或待实测。UV fallback 和描边有 `require = 0` 的旧钩子。 | 装备转发、描边、逐骨骼材质、纹理补间与 UV 钩子保留完整入参，包括网格替换及裁剪。按新 CPU/VBO、混合/透明队列、阴影通道核对 material/UV/uniform 的设置与恢复时机。复查 `ModelInstanceTextureGradeMixin` 的 `require = 1` 修改点。 | Cubic/BOBJ 的主渲染、Shape Keys、硬件/CPU fallback、拾取、Weld、材质替换、PBR、附魔和描边均有实际画面对照。验证连续提交另一模型后无残留 UV、材质或 stencil 状态，删除旧描述符和复用后无消费者的钩子。 [Cubed 渲染入口](../src/main/java-bbs28/gbeic/bbsplusplus/mixin/ModelInstanceMixin.java) · [上游 ModelInstance](../../bbs-fs-dev-1.20.1/src/client/java/mchorse/bbs_mod/cubic/ModelInstance.java#L1021) |
| **A12 Fluid、粒子、可选集成及 1.21.11 提交** | `Form.anchor` 字段已移除，Fluid 在共享代码和 1.21.11 路径依赖旧附着点。1.21.11 的逐骨骼提交、材质和 Iris 走独立路径。 | 根据 2.8 附着与父级变换的数据来源重新接 Fluid，核对旧存档中的附着数据、本地 pivot 和世界坐标。逐版本核对 AAA、ItemSpray、Fluid、视频伪装和 VFX/IRLite/IRLights 等可选集成。1.21.11 保留 single-material 模型传递的 albedo link 及 `getTexture()` 兜底。 | 多模型及父骨骼附着、切场景、暂停和拖动后效果正确。每项可选依赖分别验证存在与缺失，Iris 含主渲染与阴影，1.21.11 还需逐骨骼材质和无 Iris。清理已失效的附着访问、反射名称和专属注册。 [Fluid](../src/main/java/gbeic/bbsplusplus/simulation/FluidController.java#L123) · [1.21.11 骨骼提交](../src/main/java-1.21.11/gbeic/bbsplusplus/mixin12111/ModelGroupSubmitMixin121.java) |

## 导出、原生能力复用与清理

| 项 | 现有失配或重叠 | 2.8 对齐动作 | 验收及删除条件 |
| --- | --- | --- | --- |
| **A13 视频、Premiere 和字幕** | `BBSRendering.getVideoFolder()`、`UIFilmPanel.applyExportSizeToBBS()`、`UIFilmRecorder.startRecording(IIII)V` 已失配，现有录屏注入保存剪辑和 min/max 范围。原生 Sequence 已支持多片段合成。 | 用 `VideoExportSettings` 和 `startRecording(VideoExportSettings, int duration, int id, int w, int h)` 承接录制，明确分辨率、码率/帧率、模糊、文件名、音频、开始结束帧以及工程文件基址。保持现有自定义目录创建和所有产物的目录一致性，原生 `resolveFolder` 在自定义目录尚不存在时会回退。XML/SRT、音频和工程目录继续由 Cubed 输出。 | 最短与跨片段导出、仅 XML/SRT、带视频/音频、相对和新建目录、重名与重复导出、取消和异常清理。验证后删旧尺寸桥、目录钩子和四整数录屏注入。 [Cubed 导出](../src/main/java-bbs28/gbeic/bbsplusplus/premiere/PremiereExportActions.java#L109) · [2.8 设置](../../bbs-fs-dev-1.20.1/src/client/java/mchorse/bbs_mod/utils/VideoExportSettings.java#L61) |
| **A14 着色器/世界曲线** | `UICurveClip.offerCurveKeys`、`IrisUtils.getShadersLanguageMap`、`ShaderCurves` 的 `processSource/reset`、旧方法覆盖及字段失配。`ShaderVariable` 构造从 `(String, String, boolean)` 变为 `(GlslOption, String)`。 | 复用 2.8 GLSL 选项解析、`UICurvePicker`、`WorldCurve` 及采样写入。按实际功能保留 Cubed 分类界面、特定包扩展和右 Ctrl 世界播放。检查含光影、无光影及切换包时的写入与恢复所有权。 | 模型外影片预览和世界播放的太阳、天气、亮度、chroma sky color 以及 shader 参数平滑且退出能恢复。原生覆盖的旧 `@Overwrite`、解析 shim、双重写入及旧字段移除。 [Cubed ShaderCurves](../src/main/java-bbs27/gbeic/bbsplusplus/mixin/shadercurves/ShaderCurvesMixin.java) · [2.8 曲线选择器](../../bbs-fs-dev-1.20.1/src/client/java/mchorse/bbs_mod/ui/film/utils/shader/UICurvePicker.java) |
| **A15 轨道分类、翻译和用户样式** | 原生将旧 IK/PHYSICS/POSE 轨道分类收敛到 BONES。Cubed 维护轨道中文覆盖及配置开关。 | 将注册映射到当前 `TrackCategory` 和 `TrackDescriptor.title`，保留 `ValueTrackStyles` 的用户覆盖顺序。对内置键逐条对照，外部和 Cubed 轨道继续使用自己的翻译，清查字符串/动态引用。 | 中英切换、用户自定义轨道名与颜色、`chineseKeyframeNames` 开关、VFX LIGHTS/AAA/ItemSpray 等外部表单显示正常。删除已被原生标题覆盖的条目及无引用语言键。 [Cubed 轨道映射](../src/main/java/gbeic/bbsplusplus/KeyframeLocalizerEntries.java) · [2.8 TrackDescriptor](../../bbs-fs-dev-1.20.1/src/main/java/mchorse/bbs_mod/film/replays/tracks/TrackDescriptor.java) |
| **A16 运动路径和相机模式** | `MotionPathMixin` 的签名计算、采样及访问字段失配。原生 MotionPath 有缓存和播放窗口。`CameraFollow` 已接管跟随期间的旁观切换。 | 用原生 MotionPath 采样和窗口，确认 Cubed 的影片级范围与设置读写是否还需保留。梳理进入/退出影片、跟随、控制/释放演员等事件的所有者，分别检查有无 BBS 服务端。 | 播放、拖动、切动作/影片、骨骼与 Spline 路径、仅跟随或编辑演员、离开世界均行为一致。删除通过对照的重复缓存/采样/切换钩子。 [Cubed 路径注入](../src/main/java-bbs28/gbeic/bbsplusplus/mixin/MotionPathMixin.java) · [2.8 MotionPath](../../bbs-fs-dev-1.20.1/src/client/java/mchorse/bbs_mod/ui/film/controller/MotionPath.java#L217) · [2.8 跟随](../../bbs-fs-dev-1.20.1/src/client/java/mchorse/bbs_mod/utils/CameraFollow.java#L41) |
| **A17 影片库、分类、撤销及其余编辑增强** | `UIDataPathList.previousPath` 和 `open(DataPath)` 已失配。影响影片库和粒子文件入口。粒子、模型方块和 Overlay 撤销各有独立路径。 | 用 `getPath()` / `goTo(DataPath)` 和实际导航回调迁移影片分组、重命名、移入目录及粒子打开恢复。沿用原生最近列表。逐面板核对撤销/重做、模型预设分组、设置、时间轴及快捷键。 | 多层路径、文件切换、删除/另存、无效路径、重开面板、撤销与重做通过后，删旧 Accessor、重复监听及孤立资源，保留仍独立的快捷工作流。 [2.8 数据列表](../../bbs-fs-dev-1.20.1/src/client/java/mchorse/bbs_mod/ui/dashboard/list/UIDataPathList.java#L48) · [Cubed 影片库](../src/main/java/gbeic/bbsplusplus/client/ui/film/FilmLibrarySupport.java) |

## 已知 Mixin 断点索引

名单来自 1.20.1 历史产物的实际注册与字节码注解对照。按类计数。执行 A03 时继续核对当前源码、注解描述符及最终 jar，包括目标签名仍存在但注入点、参数或调用顺序已经改变的情况。

| 归属 | 数量 | 已定位的类与旧目标 |
| --- | ---: | --- |
| A04 | 1 | `UIOverlayUndoHistoryMixin` 的旧 `addOverlay` 尺寸重载。 |
| A05 | 3 | `IUIKeyframeGraphMixin` 的 `setValue`，`UIKeyframeEditorSplitMixin`、`UIKeyframeInspectorEmbedMixin` 的 `pickKeyframe`。 |
| A06 | 5 | `UIBoneListPresetAutoSaveMixin` 的 `bonePresets`，`UIModelIKFormPanelMixin`、`UIModelPhysicsFormPanelMixin`、`UIModelConstraintsFormPanelMixin` 的已删除面板类，`ModelIKDebugLimbPickMixin` 的 `render / renderStencil`。 |
| A07 | 3 | `UIPoseFactoryEditorMixin` 的 `apply / keyframe`，`UIPoseTransformsBoneSkipMixin` 的 `applyBones`，`UIPoseFactoryEditorAccessor` 的 `keyframe`。 |
| A08 | 1 | `UIClipsInvoker` 的 `factory: IFactory`。 |
| A11 | 4 | `ModelInstanceMixin` 的旧 `renderHybrid`，`ModelFormRendererEquipmentMixin` 的旧 `render`，`CubicCubeRendererMorphMixin` 的 `captureOnly`，`CubicVAORendererMixin` 的 `drawVaoGroups`。 |
| A13 | 2 | `UIFilmRecorderMixin` 的 `startRecording(IIII)V`，`BBSRenderingGetVideoFolderMixin` 的 `getVideoFolder`。 |
| A14 | 3 | `UICurveClipMixin` 的 `offerCurveKeys`，`IrisUtilsMixin` 的 `getShadersLanguageMap`，`ShaderCurvesMixin` 的旧解析/重置注入、覆盖与字段。 |
| A16 | 1 | `MotionPathMixin` 的 `signature(Replay, FilmTarget)`、`computeSampledTrajectory` 及 `sampledTrajectory` 访问。 |
| A17 | 3 | `UIDataPathListFilmLibraryMixin` 的 `previousPath`，`UIDataPathListOpenAccessor` 和 `UIDataPathListParticleMixin` 的 `open(DataPath)`。 |
| **合计** | **26** | 直接链接断点还包括构造器、字段和普通调用，分别由各任务对应。 |

## 实施顺序

| 阶段 | 依赖及交付 |
| --- | --- |
| **1. 固定基线与注册** | A01–A03。先固定 1.20.1 样本的编译、运行和织入输入，为其余目标登记各自基线。确认旧存档读取入口及注册 ID。 |
| **2. 迁移数据和编辑入口** | A04–A10、A17。先适配面板及关键帧写入，随后接入 Rig/Pose、剪辑、回放和动画采样。用备份样本检查旧文件读取、编辑、另存、重开。 |
| **3. 迁移渲染和输出** | A11–A14。验证模型/材质、附着、粒子、导出及曲线。按版本核对 1.20.x 和 1.21.11 的实际实现。 |
| **4. 验收后删除冗余** | A15–A16 及各项清理条件。先对照原生实现覆盖的行为，随后删已被替换的入口、配置和私有资源。对允许发布的每个目标重跑整体验收。 |

## 验收与发布门槛

| 验收 | 通过条件 |
| --- | --- |
| **编译、打包与链接** | 每个目标独立构建成功。用各自 2.8 jar 重扫当前源码和最终 Cubed jar，BBS 2.8 引入的失配引用为 0。逐条确认继承/依赖解析差异，继续查注册注解、可选类和实际打包的访问拓宽。 |
| **织入和客户端** | 同版本 BBS、Fabric 与对应 Cubed 产物实际启动，关键编辑动作触发对应注入。检查启动、进入游戏、打开/退出影片、选中关键帧、载入剪辑、渲染和导出时无链接或 Mixin 错误。 |
| **存档与功能回归** | 备份过的 2.7 影片、回放、表单、粒子、骨骼/Pose 预设、首选项和第三方注册项读取成功。回放检查关键数据及时间一致，修改另存、重开后仍可用。保留功能跑过各任务的正向、取消及切换用例。 |
| **原生重复与遗留接口** | 被替换的功能来自一个实际生效的入口。对 2.8 jar 按旧类名、描述符、Mixin/Access Widener、反射目标、语言键、设置键与资源路径回扫。删除无消费者的类、访问器、兼容分支、注册和资源。仍供 2.7 构建使用的代码有明确的版本边界。 |
| **跨版本发布** | 发布兼容范围与实际通过的 MC/BBS 组合一致。当前 1.20.4、1.21.11 的 2.8 基线尚待确认，拿到各自基线后复核全部共享断点及专属调用再标记完成。 |

### 静态审计复现

- 使用 `bbs-addon-27-to-28` 的 `scan_addon.py <Cubed jar> --bbs <对应 2.8 jar> --baseline <对应 2.7 jar>`。历史扫描使用的三个样本的 SHA-256 见下表。原 Cubed jar 的路径已生成本轮新产物，历史统计以扫描报告和下表的哈希为准。6 条 `PRE-EXISTING` 来自仅拿 BBS jar 做继承解析的情况，完整类路径仍须验证。
- 从生成 jar 的 `fabric.mod.json` 读取启用的 Mixin 配置，逐项对照 `@Mixin`、`@Inject` / `@At`、`@Redirect`、`@Shadow`、`@Accessor`、`@Invoker` 和 `@Overwrite` 的类、字段与方法描述符。再用运行回归验证静态比对无法确定的调用点、序号和处理器形参。

| 审计文件 | SHA-256 |
| --- | --- |
| Cubed 3.7 1.20.1–1.20.4（历史样本） | `92A73F183F247279D7CACDD460B453E69047B7E2BC123970BD5D40E58E7A1B8C` |
| [BBS 2.7 1.20.1](../libs/archive/bbs-2.7/bbs-2.7-1.20.1-zh_CN.jar) | `3616EF4892945B7AB769FC2073B001A789B8D2A110227B3E4D4489879A98DA10` |
| [本机 BBS 2.8 1.20.1](../../bbs-fs-dev-1.20.1/build/libs/bbs-2.8-1.20.1.jar) | `2340E80EB2C7F1063D19AAB7C3D60EF5FE4A748E529E6C14468C4A0AB29BCB28` |
