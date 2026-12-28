# GregTech (GTQT Fork) 工程开发规范

本文件是 `GregTech`（`master` 分支）的工程开发规范。所有新增代码、缺陷修复和重构均须遵守；若仓库中的旧代码与本文冲突，以本文为准，不要照搬历史遗留的不规范写法。

---

## 1. 项目概览、构建环境与下游依赖

- **项目简介**：基于 GTCEu 2.9 的 Minecraft 1.12.2 核心基础库（modid 为 `gregtech`，构建产物为 `build/libs/gregtech-meowmel-1.12.2-2.0.0.jar`）。
- **构建环境**：始终使用仓库自带的 Gradle Wrapper（`gradlew`/`gradlew.bat`）与 RetroFuturaGradle；基于 MC 1.12.2、Forge 14.23.5.2847、`stable_39` mappings。项目通过 Jabel 支持部分 Java 17 语法，但**目标字节码为 Java 8**，不得调用 Java 8 运行时不存在的 JDK API。项目启用了 Mixin（`mixins/`，核心加载类 `GregTechMixinLoadingPlugin`）与 Access Transformer（`gregtech_at.cfg`）。
- **下游依赖范围**：本仓库被工作区内的下游模组直接依赖（`GTQTCore`（已吸收原 `GregTechFoodOption` 与 `GregTech-SteamTech`）、`Pollution`、`DrTech`、`GTQTPackCompat`、`ApplyGray`、`GTQTGalaxy`、`Satisfactory-MC`、`QuantumHue-Visualizer`）。这些下游模组不仅使用 `gregtech.api.*`，还大量直接引用 `gregtech.common.*`（`blocks`、`metatileentities`、`items`、`ConfigHolder`）和 `gregtech.client.*`（`renderer`、`utils`）。**修改任何 `public`/`protected` 签名或删除类之前，必须先在这些下游仓库中核对所有调用点。**

---

## 2. 异常处理与 Fail-Fast 原则

Fail-Fast 的核心是**不写掩盖问题的容错代码、不悄悄降级处理**，而不是“遇到任何异常输入都让服务端崩溃”。所有校验按错误来源分三类处理：

1. **玩家、世界与外部模组输入：明确拒绝并记录日志或提示玩家，不要自行猜测修补**
   - 适用场景：玩家交互与手持物品、世界方块或 TileEntity 状态、来自其他模组的 `IItemHandler`/`IFluidHandler`/`ItemStack`/`FluidStack` 输入、读取损坏的外部 NBT、第三方模组集成回调。
   - 处理方式：校验失败时直接 `return` 失败状态或向玩家提示；发生异常时无条件用 `GTLog.logger.error(...)` 记录上下文。**不得**为了勉强继续运行而猜测默认值、无提示丢弃玩家数据（如无线电网余额）或改用替代数据。
2. **内部逻辑错误、非法状态与持久化格式不兼容：立即抛异常**
   - 适用场景：内部调用违反非空或参数范围约定、状态机非法切换、注册表冻结后尝试写入、持久化数据版本不兼容、在错误线程调用核心逻辑、模拟校验通过但实际扣除材料中途失败。
   - 处理方式：立即抛出 `IllegalArgumentException`、`IllegalStateException` 或对应的具体异常，不得通过直接返回 `false`/`null`/空集合或进入失效的只读状态来掩盖缺陷。
3. **无意义的防御代码：直接删除，不得新增**
   - 不得使用宽泛的 `catch (Exception / RuntimeException / Throwable)` 捕获并忽略异常，也不得把错误日志藏在 `ConfigHolder.misc.debug` 开关之后。
   - 不得在 tick、配方匹配、槽位分配、结构校验等高频路径中无条件 `new ArrayList<>()`、`Collections.unmodifiable*`、动态重建 `FluidTankList` 或重复进行多轮模拟。
   - 不得在运行于 MC 服务端主线程的单线程代码（如 `WorldSavedData`、MTE 与 `RecipeLogic` 的 tick）中滥用 `synchronized`、`ConcurrentHashMap`、`CopyOnWriteArrayList` 或多余的 `ReentrantLock`。
   - 不得使用没有容量上限的静态诊断表或日志限流 `Map`（例如用 `BlockPos` 或 `identityHashCode` 拼接字符串作键的全局表，长期运行会导致内存泄漏）。
   - 不得对内部数据做 SHA-256 摘要校验或 NBT 未知键白名单检查（直接忽略未知 NBT 键即可保持向前兼容；变更检测改用脏标记或递增版本号）。
   - 不得对自带空值实例的类型再套一层 `Optional`（例如不要写 `Optional<ItemStack>`，直接返回 `ItemStack.EMPTY`）。

---

## 3. 哈希与相等性规范

- **不得直接用原始 `ItemStack` 或 `FluidStack` 作为 `HashMap` / `LinkedHashMap` / `HashSet` 的键**：必须使用 fastutil 的 `Object2*OpenCustomHashMap` 搭配 `ItemStackHashStrategy` / `FluidStackHashStrategy`（存入前先 `copy()`，避免外部修改破坏哈希表），或者改用值列表、不可变键对象。
- **值对象必须同时维护 `equals()` 与 `hashCode()`**：两者参与比较的字段必须一致；数组字段使用 `Arrays.equals` 和 `Arrays.hashCode`；与顺序无关的 `Map`/`Set` 比较要对应使用与遍历顺序无关的求和或异或哈希；用 `BlockPos` 作不可变键的字段时，构造方法必须调用 `pos.toImmutable()`。
- **禁止使用 `Math.abs(hashCode()) % N`**：当哈希值为 `Integer.MIN_VALUE` 时取绝对值仍为负数，统一改用 `Math.floorMod(hashCode, N)`。
- **配方对象去重**：调度器、迭代器等按对象实例去重时，优先使用 `ReferenceOpenHashSet<Recipe>`，避免触发依赖顺序或忽略 `IRecipeCondition` 的 `Recipe.equals`。
- **上游既有哈希实现的改动范围**：`Branch.specialNodes` 已改为按规范键 O(1) 分桶并显式执行谓词匹配（不得再通过非对称 `equals()` 夹带谓词判断）；核心哈希策略（`ItemStackHashStrategy`、`FluidStackHashStrategy`、`NBTMatcher`、`NBTCondition`、`Property*` 等）也已补全 `equals`/`hashCode` 约定并消除基本类型装箱。除此之外，上游 GTCEu 原有的哈希与兼容逻辑若未发现实际缺陷，不要擅自推翻重写。

---

## 4. 代码设计约束与存档兼容

- **不得通过整文件复制来新建变体类**：新增变体（如 `Huge*`、`*Suit`、`*Renderer`、`*Bus`、`*Hatch`）必须通过构造方法参数化或抽取公共基类实现；为了兼容性必须保留旧类名时，子类只保留必要的构造方法和差异配置。
- **避免过度封装与重复造轮子**：禁止编写只有一个调用方的薄包装类、只做简单转发的中间层、大量重复的链式转发方法；禁止绕过 MC `markDirty()` 机制自建同步写盘回读或 WAL 持久化框架；禁止把调试或测试专用代码放进 `src/main`。
- **不得新增 MUI1 代码**：`gregtech.api.gui` 与 `gregtech.common.gui` 已冻结，不再扩展；所有新增和重构的 UI 统一使用 MUI2（`gregtech.api.mui` / `gregtech.common.mui`），不要自行编写原生 OpenGL 控件框架。
- **保持存档与跨仓库 ID 兼容**：
  - 已发布的 `MetaTileEntity` ID、`MetaValueItem` ID、`Block`/`Item`/`Fluid` 注册名以及持久化 NBT 核心键名，不得改名、修改编号或复用。
  - `Material` 名称直接映射至全局无命名空间的 `OreDictionary` 与 `FluidRegistry`，不得修改已有材料名或引入与其他模组重名的材料。
  - `"gregtech"` 网络通道由本仓库与下游 `@GregTechModule` 共用，数据包的注册顺序只能向后追加，不得重排。

---

## 5. 单元测试规范

- **不得编写庞大的假控制器、假世界或假 `MetaTileEntityHolder` 集成测试**，也不要针对临时修补堆砌冗长的回归测试。
- **所有新增测试必须是聚焦单个类或方法（最小测试范围）的纯单元测试**：
  - 直接测试目标算法、哈希与策略、数据结构、编解码器（Codec）、状态转换或校验逻辑；不启动 Minecraft 环境，或只做最小化的静态初始化。
  - **规模限制**：单个测试类不超过 **200 行**，单个 `@Test` 方法控制在 **10–30 行**，每个 `@Test` 只验证一个明确的行为。
  - **禁止复制测试辅助代码**：不得在测试文件间复制 `bootstrap()`、`TestEnergyContainer`、假控制器或 12 参数的 `new Recipe(...)` 构造代码；共用的精简测试辅助类统一放在 `gregtech.testutil`。
  - **禁止依赖私有实现细节**：不得利用同包访问权限或反射修改私有集合和内部缓存字段，也不得为待清理的防御代码编写固化内部实现的测试。
  - **Mockito 使用规范**：推荐使用 Mockito Mock 职责单一的外部接口（如 `ICleanroomProvider`、`IEnergyContainer`、`IItemHandler`、`IFluidHandler`、`IItemSource`）来模拟所需状态；禁止 Mock `World`、`EntityPlayer`、`MetaTileEntity` 等庞大的 Minecraft 具体类，禁止编写强依赖内部调用顺序的 `verify(...)` 断言。
  - **禁止无意义的布局样板测试**：不要编写没有实际校验意义的 `aisle(...)` 字符布局样板测试。
  - **静态状态必须还原**：测试中修改全局静态注册表或配置时，必须在 `finally` 中恢复原状。
  - **多方块朝向改动必测**：凡修改 `StructureDefinition` 朝向、`getFrontFacingForStructure()` 或 `buildPreviewShape()`，必须补充纯 JUnit 5 单元测试，使用 `RelativeDirection.setActualRelativeOffset(...)` 覆盖全部水平朝向的坐标计算。

---

## 6. `@SideOnly(Side.CLIENT)` 独立服务端安全与代码风格

- **独立服务端安全**：
  - 不得在双端共享类中使用 `@SideOnly(Side.CLIENT)` 修饰带内联初始化或 `static {}` 赋值的 `static` 字段（Forge 的 `SideTransformer` 会删除字段但保留 `<clinit>`，独立服务端加载该类时必然抛出 `NoSuchFieldError` 或 `NoClassDefFoundError`）。
  - `common/` 与 `api/` 中不得直接引用 `net.minecraft.client.*` 或 LWJGL；客户端渲染和 Tooltip 方法（`addInformation`、`getBaseTexture`、`getFrontOverlay`、`renderMetaTileEntity` 等）必须标注 `@SideOnly(Side.CLIENT)`，客户端专用逻辑放在 `client/` 或 `ClientProxy` 中。
  - 双端共享入口（`@Mod` 生命周期、事件监听、网络数据包处理器）在调用客户端代码前，必须先做运行时的客户端/服务端判断。
- **代码风格**：
  - **禁止通配符导入（`import xxx.*;`）**，仅显式导入实际使用的类，不留未使用的 import。
  - 日志统一使用 `GTLog.logger`，禁止使用 `e.printStackTrace()` 或 `System.out`。
  - 禁止使用已废弃的 `net.minecraft.util.text.translation.I18n.translateToLocal*`；Tooltip 使用 `TooltipBuilder`、`KeyUtil`、`IKey` 或 `LocalizationUtils`，不要用 `+` 或 `StringBuilder` 拼接 `TextFormatting`。
  - 同步维护 `en_us.lang` 与 `zh_cn.lang`，放在对应功能分组下，不留重复键和废弃键。

---

## 7. 构建、验证与下游同步

```powershell
git diff --check
.\gradlew.bat compileJava --console=plain
.\gradlew.bat cleanTest test --console=plain
.\gradlew.bat build --console=plain
.\gradlew.bat runServer --console=plain
.\gradlew.bat runClient --console=plain
```

1. **常规逻辑改动**：必须执行 `git diff --check`、`compileJava` 和 `cleanTest test`，并核对 `build/test-results/test/TEST-*.xml`，确认测试总数符合预期且 0 failures、0 skips。
2. **启动与运行检查**：改动涉及 `@SideOnly`、网络包、注册流程或 Mixin 时，必须运行 `runServer`（启动至 `Done` 后输入 `stop` 正常退出，日志无类加载报错）；涉及材料、配方、多方块或渲染时，必须运行 `runClient` 确认加载正常。
3. **下游同步与编译验证**：修改任何下游可见 API 后，执行 `build`，将生成的**主混淆 jar**（`build/libs/gregtech-meowmel-1.12.2-2.0.0.jar`，**注意不是** `-dev.jar` 或 `-sources.jar`）复制到受影响下游仓库的 `libs/` 目录并验证编译通过。
4. **Git 提交要求**：不提交 `run/`、`logs/`、`build/` 等未跟踪的运行与构建目录；按改动文件精确执行 `git add`；不使用破坏性 Git 命令，未经明确要求不执行 `push`。
