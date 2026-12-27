# 方块实体渲染管线深度优化设计：静态网格缓存（Mesh Cache）

> 状态：设计稿（待评估）
> 目标版本：1.21.11
> 作者：MioHr
> 日期：2026-08-12

## 1. 背景与目标

1.21.2+ 渲染重构后，方块实体（BE）渲染采用 **extract（每 tick）→ submit（每帧）** 架构。
大量容器（箱子/告示牌/潜影盒）场景下，已交付的优化（`BlockOptimizer` / `SignOptimizer`）覆盖了 **extract 层**：

| 优化 | 层级 | 效果 |
|---|---|---|
| Render Distance 剔除 | extract 前 | 超距容器不进提取管线 |
| State Cache | extract 层 | 静态容器跳过 `getRenderer → shouldRender → createRenderState → extractRenderState` 全链路，每 N tick 才全量刷新（分类差异化：告示牌 1/20、闭合容器 1/10） |
| Lid Animation 开关 | tick 层 | 可选关闭盖子动画 ticker |

**剩余的大头在 submit 层**：静态箱子的模型网格**每一帧都被完整重建并上传 GPU**——这是提取层缓存无法触及的、真正的"屎山"。

**目标**：让静态容器（盖子闭合、无动画、无破坏）的网格**只构建一次**，之后每帧直接复用，消除每帧的顶点重建开销。

## 2. 管线研究（javap 反编译 1.21.11 确认）

### 2.1 提交链路

```
ChestRenderer.submit(state, pose, collector, cameraState)      [每帧 × 每个箱子]
 ├─ PoseStack: push → translate(0.5) → rotateY(-angle) → translate(-0.5)   ← 盖子角度变换
 ├─ open = 1 - (1 - state.open)³                                            ← 开合曲线
 ├─ Sheets.chooseMaterial(state.material, state.type) → Material
 ├─ Material.renderType() → RenderType
 ├─ materials.get(material) → TextureAtlasSprite
 └─ collector.submitModel(model, open, pose, renderType,
                          lightCoords, NO_OVERLAY, -1, sprite, 0, breakProgress)
      └─ SubmitNodeStorage.submitModel
           └─ SubmitNodeCollection.submitModel
                └─ 生成 ModelSubmit(pose, model, state, lightCoords, sprite, ...) 加入列表
```

### 2.2 顶点生成（真正的浪费点）

`ModelSubmit` 是 **Record**（不可变参数快照）。**顶点并不在 submit 时生成**，而是在渲染帧消费 `modelSubmits` 列表时：

```
消费列表 → model.render(state, pose, ...) → ModelPart.render → 顶点计算 → GPU
```

**静态箱子**（`state.open == 0 && state.angle == 0 && breakProgress == null`）的模型姿态完全固定，
`ModelSubmit` 中唯一每 N tick 变化的参数是 `lightCoords`（光照）——**其余参数每帧完全相同，
顶点数据每帧重建是纯浪费**。

## 3. 方案设计

### 3.1 总体架构

```
┌─ extract 层（已优化）────────────────────────────┐
│  静态容器 → 跳过提取，缓存 render state（1/N tick 刷新）│
└───────────────────────────────────────────────┘
                      ↓ render state
┌─ submit 层（本次优化目标）────────────────────────┐
│  静态容器（open==0 && angle==0 && 无破坏）          │
│   → 不调 vanilla submitModel                      │
│   → 使用/构建【缓存网格】                            │
│   → 每帧只提交缓存网格（0 顶点重建）                   │
│  动态容器（动画中）→ vanilla 原路径                  │
└───────────────────────────────────────────────┘
```

### 3.2 缓存键与失效

**缓存键**：`(BlockPos, lightCoords, ChestType, ChestMaterialType)`
（double chest 的 type/material 变化时自然失效；区块卸载重载后 BlockPos 相同但 BE 重建——lightCoords 采样会变，或直接以 BE 实例 + pos 双键）

**失效条件**：
| 事件 | 处理 |
|---|---|
| 开箱/关箱动画开始（open > 0） | 立即失效 → vanilla 路径 |
| 动画结束（open 回到 0） | 重新构建缓存网格 |
| lightCoords 变化（每 N tick 刷新时检测） | 重建缓存网格 |
| breakProgress 非空（破坏中） | 不缓存 |
| 方块被破坏/替换 | 缓存条目随 BE 移除清理（WeakHashMap 或按 section 清理） |

### 3.3 路径 A：CPU 顶点捕获缓存（推荐先做）

**思路**：首次需要渲染静态箱子时，走一次 vanilla 的 `model.render` 到独立 `BufferBuilder`，
**捕获生成的顶点字节**（格式 + 索引），之后每帧直接提交捕获数据，跳过 ModelPart 树遍历与顶点计算。

```
首次：model.render(state, pose, ...) → BufferBuilder → 捕获 MeshData(byte[]) → 缓存
之后：直接提交缓存的 MeshData（RenderType 的原有上传路径）
失效：lightCoords 变化 / 动画开始 / 破坏
```

**需要研究/实现**：
1. 消费 `modelSubmits` 的代码位置（渲染帧）——注入点
2. `ModelPart.render` 的顶点输出格式（VertexFormat、索引）——用 vanilla 自身的 BufferBuilder 捕获
3. 缓存 MeshData 的提交路径——复用 vanilla RenderType 的上传机制（`MeshData` 类型 1.21.2+ 存在）

**优点**：不改 GPU 缓冲管理，全部在 CPU 顶点层复用；vanilla 上传路径不动，渲染结果逐位一致。
**风险**：低-中（顶点格式需与 RenderType 匹配；光照/破坏边界处理）。

### 3.4 路径 B：跨帧 GPU 持久缓冲（终极形态）

**思路**：利用 1.21.2+ 已有的现代化基础设施 `CrossFrameResourcePool`（`GameRenderer.resourcePool`），
把静态箱子的网格上传到**持久 GPU 缓冲（VertexBuffer）**，每帧直接 draw 缓存缓冲，连 CPU 顶点提交都省掉。

```
首次：model.render → 顶点 → 上传到持久 VertexBuffer（跨帧池管理）
之后：每帧 draw(vertexBuffer) 一次（单 draw call）
```

**优点**：最彻底的现代化（GPU 驻留网格 + 直达 draw call）；进一步可做**同材质静态箱子 instancing 合并**（N 个箱子 1 次 draw）。
**风险**：高（VertexBuffer 生命周期/跨帧池语义/上传时机需运行时验证；与 Sodium/Iris 的兼容性未知）。

## 4. 实现步骤（建议顺序）

1. **阶段 1（路径 A 最小闭环）**：锁定消费 `modelSubmits` 的注入点；`ChestRenderer.submit` 层拦截静态箱子；
   捕获 + 复用 CPU 顶点；lightCoords 驱动失效。
   - 验证点：箱子房 FPS 提升、开合/光照/破坏全部正常
2. **阶段 2（覆盖全部静态 BE）**：把缓存从 ChestRenderer 泛化到 SignRenderer / ShulkerBoxRenderer（告示牌最静态，收益最直接）
3. **阶段 3（路径 B 可选）**：跨帧持久缓冲 + instancing 合并

## 5. 风险与对策

| 风险 | 对策 |
|---|---|
| 顶点格式/RenderType 不匹配 → 画面错误 | 阶段 1 逐位对比 vanilla 渲染结果；仅缓存 cutout（不透明、无序）类型 |
| 光照更新遗漏 → 箱子在暗处不刷新 | lightCoords 作为缓存键的一部分 + 每 N tick 强制校验 |
| 开合动画边界竞态（open 恰为 0 但即将动画） | 缓存判定与 extract 层 State Cache 共用同一静态判定（`getOpenNess <= 0`），动画开始于服务端 blockEvent → 下一 tick 必失效 |
| Sodium/Iris 兼容性 | 方块实体渲染不走 Sodium 的区块网格路径（已确认），但需实机验证 |
| 内存占用 | 每格静态箱子一份网格（约 1-2 KB）；WeakHashMap 随 BE 回收；可加缓存条数上限 |

## 6. 验证计划

1. 进入 500+ 箱子仓库，`F3` 对比开关模块的帧时间（`Frame time` / `GPU` 行）
2. 视觉检查：开合动画、光照变化（放火把/挖方块）、破坏进度、相邻双箱
3. Sodium / Iris 开启状态各测一轮
4. 长时间挂机观察内存曲线（缓存泄漏检查）

## 7. 收益预期

| 场景 | 当前（提取缓存后） | 加网格缓存后 |
|---|---|---|
| 500 静态箱子（仓库） | 每帧 500 次模型顶点重建 | 每帧 0 次重建（draw 复用） |
| 开合动画中 | 每帧重建（必要） | 不变（动画箱子走 vanilla） |
| 告示牌墙 | 每帧重建 | 0 重建 |

静态为主的大仓库场景，**渲染线程帧时间预计下降 30%~60%**（箱子渲染在 BE 提交中占比最高的场景）。
