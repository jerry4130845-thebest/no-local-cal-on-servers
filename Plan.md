# NLCS 0.1 试验版｜多人大厅和养殖场的实体降载

> 状态：0.1 源码已落地，NeoForge 21.1.264。未运行云端构建，未进游戏实测。用法见 [README](nlcs/README.md)。

实施记录：F6 循环 A/B/C，F7 旁路，F8/F9 分类，F10 统计。独立审查后将键位构造移至注册事件；限定 AFTER_CUTOUT_BLOCKS 到 AFTER_ENTITIES；补充相机准星远距离保护、实体卸载回收和异常重试。低帧下容许最多 5 tick 的采样间隔，超过则重计。实际 C 表示本帧发生替换。已用本机 264 字节码核查关键签名；未实现 WI-Zoom 专属识别。原姓名路径的运行时访问、第三方事件前后配对仍需上机验证。

## Part 1：执行摘要（30 秒速览）

### 1. 第一版要回答什么？

在同一群玩家或动物面前，把远处静止实体换成简单方块，帧时间能省多少？为了识别它们，RAM 缓存和状态检查又要花多少？把两笔账分开测。

| 模式 | 屏幕上看到什么 | 实际动了什么 |
|---|---|---|
| A 旁路（启动默认） | 现有整套模组的画面 | 不跟踪实体、不替换模型，只留切换入口和可选计时 |
| B 只观察 | 与 A 一样 | 在 RAM 记静止时间、姿势和保护状态，统计有多少能简化。它本身可能更慢 |
| C 方块试验（手动开） | 远处静止的玩家或牛、羊、猪、鸡变为有光照的实心长方体 | 复用 B 的判断，跳过符合条件的完整模型绘制；玩家、动物可分别开启 |

**只在远程多人世界工作，服务器不用装。** 默认不改画面。缓存放 Java 堆，不存截图、不回读显存、不落盘。方块仍由 GPU 正常绘制。第一版不取消实体 Tick，不动碰撞箱、粒子、鱼钩、TNT 和网络校正。真正省下的是 C 中被替换的模型渲染；先用数据决定下一步值不值得碰物理。

### 2. 兼容风险和退路

实例中有 46 个 JAR，另有 1 个停用文件。多个模组涉及同一渲染路径。优先走 NeoForge 公开事件，不覆盖原版渲染器。光影开启、无法确认当前渲染通道、特殊外观无法安全处理时保留现有模型，并显示原因。不能静默把没生效的 C 当成性能结果。

起始建议：远于 16 格、玩家连续静止 15 秒，动物静止 3 秒才简化。靠近 12 格内、瞄准、移动、转头、受伤或交互时恢复。只判断“看起来静止”，不判定服务器 AFK。方块会隐藏衣甲等外观，不适合作为竞技默认值。

### 3. Jerry 验收清单

- [ ] 原模组组合能启动、进服、切服和重连；单人不生效。A/B 画面一致，C 一键恢复 A。
- [ ] 大厅只开玩家，养殖场只开动物；分别看实际替换数。走近、转头、换装、挥手、喂食和瞄准时恢复；不穿墙、不显示隐身玩家、不重复绘制。
- [ ] 试一次鱼竿拉 TNT，比较 A/C 的钩挂、收杆、位置校正、爆炸显示。开关光影、重载资源后无残影或崩溃。
- [ ] 按文末对照表记录帧时间。若 C 比 A 慢或无法稳定提速，不默认开启；若几乎没有静止动物，先查覆盖率。

---

## Part 2：Agent 执行蓝图

### 1. 约束与兼容证据

目标：Java 21、Minecraft 1.21.1、NeoForge 21.1.264（实例目录标识，实际加载版本待启动日志核对），纯客户端。只读检查位置：`D:\Jerry's\MCJE\.minecraft\versions\1.21.1-NeoForge_21.1.264\mods`。停用项为 reforgedplaymod。只核对文件名和顶层 JAR 内部分 Mixin 类名，未执行 JAR，没验证注入点、启用条件、嵌套依赖或运行兼容性。

| 现场证据 | 设计决定及重点回归 |
|---|---|
| GPUShift 1.2.8-bugfix.2、ModernFix 5.27.24、Sodium Extra 0.9.3 出现 LivingEntityRenderer 相关混入类 | 优先验证事件是否可达；检查取消绘制是否破坏其他模组前后配对状态。无可靠入口则禁用替换，不能强抢优先级 |
| Quick Skin 3.0.1、3D Skin Layers 1.11.2、ModernFix 出现 PlayerRenderer 相关类 | 不替换皮肤资源或修改共享模型。玩家和动物分开熔断，检查恢复后皮肤、盔甲、披风、名字和语音标识 |
| Iris 1.8.14-beta.1、Polytone 3.11.1、RRLS 5.0.10 出现 EntityRenderDispatcher 相关类 | 不接管分发器；光影包启用或状态未知时 C 回 B。区分安装 Iris 和启用光影，禁止无条件链接可选类 |
| Lithium 0.15.4 有 EntityTickList 相关类；AsyncParticles 21.1.4.5 有 ClientLevel 相关类 | 不碰实体集合、物理、异步粒子队列；不从后台线程读世界 |
| 同目录有 Sodium 0.8.13-beta.1、ImmediatelyFast 1.6.13、LambDynamicLights 4.8.10、motionblur 1.1.0 | 使用现有渲染缓冲和当帧光照；不强制刷新、不缓存帧缓冲。测动态光、切视角、拖影 |
| FpsReducer2 2.10、WI-Zoom 1.6、spark 1.10.124、Jade 15.10.6、keyprofiles 0.1.0 | 测量时保持前台，记录限帧；变焦期能可靠识别则恢复。检查瞄准提示和键位冲突，按键可重绑；spark 只作可选分析 |

其余模组随整套回归。类名重叠只标明检查方向。若启动就崩，游戏内开关救不了：用户退出后仅停用 NLCS，保留首个异常和 Caused by 链；不要求先拆掉整套旧模组。

### 2. 分步实施（批准后）

**Step 1 · 工程和兼容性门槛。** 工作区原为空，现有本计划，勿覆盖。先规划 `.github/workflows/build.yml`，新工程用 `mc_scaffold` 在空子目录 `nlcs/` 生成；CI 在该目录执行。先核实目标 21.1.264 可解析，模板若固定其他版本，变更依赖前确认，不静默换版本。核对客户端入口、加载元数据和无服务端依赖。先核对该版事件源码的取消语义、名字渲染、姿态栈和前后事件配对，再确定能否替代模型；不新增硬前置，不写全局 Mixin。需改变范围先停下讨论。

**Step 2 · RAM 状态表。** 拟在 `src/main/java/.../client/` 内分 `SessionState`、`IdleTracker`、`RenderPolicy`。只追踪当前世界已进入绘制候选的远程玩家及原版四种动物，按需建表，不每帧扫描全世界。世界代次 + 实体 ID + UUID 校验；不持有实体、世界、皮肤或装备对象。缓存原始数值、静止起点、最后观察时刻、保护位及判定。初始上限 4096 条，满表走原模型，分批回收过期条目，卸载、断线、换世界、重载及 A 模式清空。上限是条目数，不虚报实际 RAM 字节。

同一实体同一客户端 tick 最多一次完整比较，帧内仍检查距离、可见性、准星和关键状态。采样中断则重计静止时间；使用固定锚点比对累计位移和角度，避免慢走者误判。先试位移 0.02 格、角度 2°，处理角度跨 ±180°。资格判定不能只看时间：移动、装备或姿势变化、挥手、使用物品、受伤重计；关键变化无法可靠识别则跳过。自己、相机主体、载具/乘客、牵绳、幼体、隐身、旁观、发光、燃烧、战斗、特殊渲染对象和未知类型保持原样。状态接收始终由原版负责。长时间静止的动物可能很少，不能把阈值自动降到零。

**Step 3 · 可选替身。** `BoxRenderer` 只在确认是正常世界主视图、通过全部保护条件且本次渲染可安全替换时工作。菜单、预览、轮廓、阴影通道及不明上下文旁路。读取当前尺寸与插值位置，不写回 AABB；按类型用低饱和颜色，正常深度、遮挡和光照，不新增姓名或透视标记。保留现有名字规则；不能保留时跳过带名目标或禁用对应类别，记录原因。避免同时拦截玩家与通用生物两次。准备失败不取消原绘制，保证矩阵成对恢复；提交后异常不能盲目重画。若只能靠侵入式注入才能生效，先交代限制，不擅自扩大范围。

**Step 4 · 控制和诊断。** `ModeController`、`Metrics`：提供可重绑的模式切换、直接旁路和两类实体开关；启动默认 A。显示请求/实际模式、当前帧候选数、替换数、主要旁路原因、缓存条数/上限和帧时间。计数按主视图去重，不把缓存命中当作省下的 Tick。统计窗口固定容量，低频更新文本；异常按类别仅记录一次，禁止逐实体刷日志。切换 B/C 允许复用有效静止状态，切 A 立即清空。

### 3. 验证与决策

**云端**：用户提交 `build` 触发 GitHub Actions，JDK 21，CI 在工程目录用 wrapper 执行 `./gradlew build`，检查成品元数据、客户端入口及原名 JAR，直传成品，不上传 Gradle 缓存。具体触发条件编码前核对。无测试源要明说，不把编译成功写成联机通过。复杂改动完成后独立审查兼容与回退。不开本地构建、不下载或启动实例、不做 Git 写操作。用户负责游戏实测。

**手测**：先确认原组合不装 NLCS 可用。固定服务器、视角、分辨率、光影和限帧，保持窗口前台，确保 FPS Reducer 未触发。分别在大厅和养殖场按 A→B→C→A，每次等 20 秒再测 30 秒，重复两轮，避免把加载卡顿算进去。场景人数明显变化或被限帧压平则重测。可用以下一行回报：

```text
场景 / 模式 / 光影 / 候选与替换数 / 帧时间中位数与P95(ms) / 缓存条数 / 异常
```

B−A 看跟踪成本，B−C 看模型替换节省，A−C 看净收益（帧时间越小越好）。试验通过建议：两轮 C 的中位帧时间均较相邻 A 均值下降至少 10%，P95 不恶化超过 5%，且通过 Part 1 的安全检查。阈值是决策建议，不是性能承诺。若 C 替换为零，先查保护原因；若替换很多仍没收益，再用现有分析工具区分 Tick、绘制和 GPU 瓶颈。截图缓存、三维顶点缓存、粒子过滤、Packet Only 和 TNT 物理均留待另行确认。

### 4. 批准后执行补充（2027-01-01）

核查时工作区仅有本计划，尚无构建脚本、wrapper、libs 或元数据。[官方 Maven POM](https://maven.neoforged.net/releases/net/neoforged/neoforge/21.1.264/neoforge-21.1.264.pom) 返回 200：`net.neoforged:neoforge:21.1.264` 对应 NeoForm `1.21.1-20240808.144430`，采用该代 Java 21；未验证完整依赖解析或实例加载版本。

| 责任 | 文件与停止条件 |
|---|---|
| B | 先写根 `.github/workflows/build.yml`（push 头提交消息为 `build` 或手动触发，upload-artifact@v7 archive: false），再用 `mc_scaffold` 建 `nlcs/`，负责构建文件、wrapper、入口、资源元数据和说明。模板版本不同已获 Jerry 明确授权改新工程为 21.1.264。 |
| C | 仅一个客户端渲染模块，负责 `nlcs/src/main/java/.../client/` 与配套语言资源；按上文实现 A/B/C，无法安全替换时说明原因并保留原绘制。 |
| D | 只静态审查全部变更，不写文件。仅 Actions 在 `nlcs/` 用 JDK 21 执行 `./gradlew build`（建议 30 分钟），核验原名 JAR 与元数据；本地不构建、不下载或启动实例、不写 Git。 |

[生物补丁](https://raw.githubusercontent.com/neoforged/NeoForge/1.21.1/patches/net/minecraft/client/renderer/entity/LivingEntityRenderer.java.patch) 显示 `NeoForge.EVENT_BUS` 的 `RenderLivingEvent.Pre` 在压栈前触发；取消会跳过模型、父类绘制及 Living Post。只用这一处观察，栈在本回调内配平，不依赖 Post 清理。[玩家补丁](https://raw.githubusercontent.com/neoforged/NeoForge/1.21.1/patches/net/minecraft/client/renderer/entity/player/PlayerRenderer.java.patch) 显示 Player Pre/Post 包围该调用，取消内层仍可能触发 Player Post，不双重拦截。

[姓名补丁](https://raw.githubusercontent.com/neoforged/NeoForge/1.21.1/patches/net/minecraft/client/renderer/entity/EntityRenderer.java.patch) 显示 `RenderNameTagEvent` 在父类绘制内触发，受三态、默认可见性与距离规则约束；取消内层后不能靠监听此事件补回。未证实等价公开路径前玩家只观察，命名、强显或姓名规则不明的动物保留原样；主视图不明同样旁路。以上源码为 1.21.1 分支，非 264 精确快照；整套模组兼容与性能待实测。

主代理确认可从 `D:\Jerry's\MCJE\.minecraft\libraries\net\neoforged\neoforge\21.1.264\` 的 `neoforge-21.1.264-client.jar` 与 `neoforge-21.1.264-universal.jar` 只读 `javap` 复核。主代理已核实实例 `net.irisshaders.iris.api.v0.IrisApi.getInstance()` 提供 `isShaderPackInUse()` 和 `isRenderingShadowPass()`；可选探测，任一为真或 Iris 已装但探测失败则回 B，两者均否仍须独立确认主视图。

C 实施提示：已 javap 264 确认 EntityRenderer.render(Entity,float,float,PoseStack,MultiBufferSource,int) 为 public，处理牵绳与原版姓名事件/可见性/虚调用。优先尝试用 Java 21 MethodHandles.privateLookupIn(LivingEntityRenderer.class, ...).findSpecial(EntityRenderer.class, "render", 对应擦除类型, LivingEntityRenderer.class) 一次解析，以当前 renderer 接收者精确调用原父类（不递归），复用原名牌规则，牵绳对象排除。若模块访问受限，不能破坏封装或伪造标签，玩家回 B，未命名普通动物按保护策略处理。核实调用顺序和签名，诊断中明确原因。主视图用 RenderLevelStageEvent 的 AFTER_CUTOUT_BLOCKS 到 AFTER_ENTITIES 等阶段核实，并用帧边界复位。
