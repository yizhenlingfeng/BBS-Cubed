# BBS Cubed 2.8 功能删除表

MC 1.20.1 的 BBS 2.8 发布包已移除已失效的上游入口，仍服务 BBS 2.7 的实现由版本源码集保留。可由上游接替的功能继续按本表对照验证。断点及运行结果见 [BBS 2.8 适配计划表](BBS28_适配计划表.md)。MC 1.20.4 和 1.21.11 的去留判定须用各自的 2.8 基线复核。

## 确认退出的 2.7 入口

| 旧入口 | 2.8 处理 | 删除完成条件 |
| --- | --- | --- |
| IK、物理、约束三个面板 Mixin。对应 [UIModelIKFormPanelMixin](../src/main/java-bbs27/gbeic/bbsplusplus/mixin/UIModelIKFormPanelMixin.java)、[UIModelPhysicsFormPanelMixin](../src/main/java-bbs27/gbeic/bbsplusplus/mixin/UIModelPhysicsFormPanelMixin.java)、[UIModelConstraintsFormPanelMixin](../src/main/java-bbs27/gbeic/bbsplusplus/mixin/UIModelConstraintsFormPanelMixin.java) | 2.8 已删除三个目标类。将预设分组和自动保存入口迁入 Rig 的 IK、Physics、Limits 分区。适配项 A06。 | 旧 Mixin 在 2.8 构建中退役，同步清理其注册、引用和专用资源。IK、物理、约束旧预设均能浏览、应用并保存。 |
| `UIBoneListFormPanel.bonePresets` 注入、`UIBoneListPresetAutoSaveMixin` 中的旧面板判断、`FormBone.joint`、`JointDoF` / `ValueJointDoF`。见 [UIBoneListPresetAutoSaveMixin](../src/main/java-bbs28/gbeic/bbsplusplus/mixin/UIBoneListPresetAutoSaveMixin.java)、[ModelPresetSnapshot](../src/main/java-bbs28/gbeic/bbsplusplus/client/ui/presets/ModelPresetSnapshot.java) | 切到 2.8 Rig 数据与预设入口，约束以实际的 `FormBone.constraints` 和 Rig Limits 语义为准。适配项 A06。 | 旧快照仍可打开，自动保存只更新当前绑定的预设。验证后移除旧字段读写、面板判断及只为旧入口服务的处理器。 |
| `UIPromptOverlayPanel` 与有宽高参数的 `UIOverlay.addOverlay` 重载。见 [适配计划 A04](BBS28_适配计划表.md#界面与编辑器) | 文本输入走 `UIPromptPopup`，功能面板预设尺寸后调用二参 `UIOverlay.addOverlay(context, panel)`，撤销上下文随实际面板宿主迁移。 | 一次提交只执行一次回调。取消、默认值、焦点、尺寸及撤销行为通过后，清除旧构造、描述符和仅服务旧重载的桥接。 |
| `UIKeys.CAMERA_PANELS_PICK_KEY`、`UIKeys.FILM_REPLAY_CONTEXT_CLEAR_IK`。见 [曲线选择器](../src/main/java/gbeic/bbsplusplus/client/ui/curves/UIShaderCurvePickerOverlayPanel.java)、[动画态编辑](../src/main/java-bbs28/gbeic/bbsplusplus/ui/forms/AnimationStateEditorSupport.java) | 分别使用语义对应的“选择曲线”和“清除 IK”键。适配项 A04、A07。 | 两个旧常量的三处引用均消失，两种操作在中英文界面中都有正确标题。 |
| 旧录屏尺寸入口和目录/录屏钩子。见 [PremiereExportActions](../src/main/java-bbs28/gbeic/bbsplusplus/premiere/PremiereExportActions.java)、[BBSRenderingGetVideoFolderMixin](../src/main/java-bbs28/gbeic/bbsplusplus/mixin/client/BBSRenderingGetVideoFolderMixin.java)、[UIFilmRecorderMixin](../src/main/java-bbs28/gbeic/bbsplusplus/mixin/UIFilmRecorderMixin.java) | 迁至 `VideoExportSettings` 和新的录屏会话接口，显式带入当前导出的时间范围、音频/字幕快照和输出目录。适配项 A13。 | 2.8 包内旧目标与尺寸写入链退出。先验证自定义目录创建、输出位置、重复导出、取消后的清理以及现有 XML/SRT。 |
| 已消失的关键帧、剪辑、影片库、着色器及渲染成员和注入点 | 按 [适配计划的接口清单](BBS28_适配计划表.md#界面与编辑器)逐项迁移。旧着色器整方法覆盖、旧选择注入及旧渲染描述符完成迁移后退出。 | 所有旧路径都有明确去向。新入口获得同样的数据和调用时机，配置与产物中没有失效的注册。 |

## 验收通过后可删的重叠实现

| 候选功能 | BBS 2.8 已有能力 | 删除前必须核对 |
| --- | --- | --- |
| 旧 IK / 物理 / 约束预设读写及部分调试 | Rig 各分区与 `RigPresets` 支持旧分区预设，`ModelForm.fromData` 读旧模型数据。调试绘制改用 Rig 枢轴帧和句柄。 [RigPresets](../../bbs-fs-dev-1.20.1/src/client/java/mchorse/bbs_mod/cubic/rig/RigPresets.java#L118) | 旧分组名、绑定、保存格式、物理风、约束以及空骨骼恢复正确。对照“隐藏 IK 调试”和自定义肢体点选的范围。能用原生读写的部分只留一条路径。 |
| 运动路径的采样缓存、签名和显示范围 | 原生可记录根、锚点、骨骼及 Spline 路径，支持播放头前后窗口，并缓存采样。 [MotionPath](../../bbs-fs-dev-1.20.1/src/client/java/mchorse/bbs_mod/ui/film/controller/MotionPath.java#L217) | 复现每部影片的窗口设置、有无关键帧和选中动作更换、暂停/拖动后的重算，以及非刚体骨骼。原生覆盖的缓存/采样逻辑可删，剩余的设置或交互差异接原生路径。适配项 A16。 |
| 光影曲线采样/写入、旧 GLSL 解析和 Picker 功能 | 原生 `UICurvePicker` 同时列出世界与光影包曲线，`WorldCurve` 支持太阳、水平角、天气、亮度与 chroma sky color，GLSL 选项走原生解析。 [WorldCurve](../../bbs-fs-dev-1.20.1/src/client/java/mchorse/bbs_mod/ui/film/utils/shader/WorldCurve.java) | 对照含/无光影环境、切包、电影预览、右 Ctrl 世界播放及退出时恢复。每种播放状态只保留一条采样写入链。分类页式选择器、光影包特殊参数及翻译如仍有行为差异，保留对应增量。适配项 A14。 |
| 本体轨道中文兜底条目 | `TrackDescriptor.title` 为内置标题，`ValueTrackStyles` 为用户名称/颜色覆盖。 [TrackDescriptor](../../bbs-fs-dev-1.20.1/src/main/java/mchorse/bbs_mod/film/replays/tracks/TrackDescriptor.java) | 以实际内置标题逐条比对，检查中英切换、自定义轨道名/颜色及 `chineseKeyframeNames`。Cubed、VFX、VFX LIGHTS、AAA、ItemSpray 等轨道保留所需翻译与样式。 [KeyframeLocalizerEntries](../src/main/java/gbeic/bbsplusplus/KeyframeLocalizerEntries.java) |
| 相机跟随期间的旁观模式切换 | `CameraFollow` 在 BBS 服务端在线时，原生可进入旁观并在停止跟随后恢复。 [CameraFollow](../../bbs-fs-dev-1.20.1/src/client/java/mchorse/bbs_mod/utils/CameraFollow.java#L41) | 分别测试进入/关闭影片面板、只开跟随、控制/释放演员、退出世界，以及服务端有/无 BBS。各状态只有一个所有者。保留仍独立的面板和演员模式行为。 [面板实现](../src/main/java-1.20.x/gbeic/bbsplusplus/mixin/UIFilmPanelGameModeMixin.java) · [演员实现](../src/main/java-1.20.x/gbeic/bbsplusplus/mixin/UIFilmControllerGameModeMixin.java) |
| 粒子、模型方块及 Overlay 的旧撤销桥 | 按面板检查原生撤销栈的宿主、合并和保存时机。 | 连续编辑、单次撤销/重做、切换到另一文件、关闭面板和另存均正确。确认原生已覆盖的监听、快照缓存和快捷键移除，保留仍需独立处理的面板。适配项 A04、A17。 |

## 保留的 Cubed 功能

| 功能 | 适配范围 |
| --- | --- |
| Premiere XML、SRT、音频和连同视频的工程打包 | 原生 Sequence 提供多片合成与成品视频。Cubed 继续输出剪辑工程、字幕与音频，复用 2.8 视频导出能力。 |
| Hotbar、Cinematic、Replay 剪辑及回放时间/控制增强 | 保持现有序列化 ID、实例读取和与第三方同 ID 的兼容策略。对齐剪辑选择、属主/委托、装备回放及叠加绘制。 |
| Rig 预设分组、自动保存、Pose 预设和动画态编辑 | 保持已有文件可读、作用域和保存时机。沿用原生 Rig 存储和可用接口。 |
| 加性/叠加动作、Molang 共享、Pose 参数刷、镜像、骨骼跳帧和动画文件同步 | 迁移 `UITrackValue`、动画采样和循环参数。`CubicRenderer.PivotFrame` 在实际 2.8 中存在，继续供 IK/动画导出使用。 |
| 纹理补间/UV、装备变换、骨骼纹理、PBR、附魔光、描边、Morph | 迁移模型网格替换和新渲染提交链。保持焊接、透明材质、拾取、Iris 正常通道与阴影通道效果。 |
| AAA、ItemSpray、Fluid、粒子 Plus、视频伪装及 VFX/IRLite/IRLights/CML 互操作 | 保持表单、材质、关键帧和配置的旧数据可读，修复版本专属渲染、附着点和可选依赖的接入。 |
| 影片库、小窗、时间轴/快捷键、设置与命令等编辑效率功能 | 原生入口可承接的部分优先复用，逐项检查配置开关、快捷键、撤销与现有用户布局。 |

2.8 的 Rig、Spline IK、Shake、Weld 预设、GLSL 预处理、Addons 管理窗口和最近数据列表使用上游实现。当前扫描未发现 Cubed 自建对应的求解器、Weld 预设管理、Addons 管理窗口或最近数据列表。Cubed 的 addon 注册和存档读取入口仍参与加载。

## 清理验收

- 一项删除关联一条适配任务和对应运行验收。改动后的 2.8 jar 须检查 Mixin 注册、访问拓宽、反射目标、语言键、设置、资源引用与实际加载的版本。
- 删除重复代码前，从备份的 2.7 影片、表单、粒子和预设做读取、编辑、另存、重开验证，确认原生迁移规则处理了既有数据。运行步骤见 [适配计划的验收表](BBS28_适配计划表.md#验收与发布门槛)。
- 每个尚有消费者的 2.7 入口留在对应的 2.7 构建范围。2.8 产物只保留实际使用的适配入口。按目标查找失效 Mixin、空转兼容分支、孤立设置和资源，再移除全仓无消费者的代码。
