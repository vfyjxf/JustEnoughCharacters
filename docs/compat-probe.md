# JECh Self-Service Compat Probe (1.21.1)

自助模组拼音兼容探测与结题系统，用于将用户的兼容缺失/破损反馈闭环自动化：

```
Issue / workflow_dispatch
  -> resolve_mod.py (下载 Modrinth / CurseForge / 直链 jar)
  -> compat-probe-analyzer scan (ASM 静态字节码分析 + generate.yaml 破损检测 + 启发式打分)
  -> 构建专属探针 Mod: jech-probe-harness-1.21.1-<loader>-<probeId>.jar (内嵌 probe-manifest.json)
  -> 用户下载放入 mods/ 与 JECh + 目标模组同启测试
  -> ProbeClassTransformer 按候选 ID 注入，仅对含 CJK 文本的查询计算 vanilla vs JECh 拼音差集 (pinyinDelta)
  -> 记录 StackWalker 调用栈 + 当前 Screen + 命中样本，导出 jech-probe/latest-summary.md & latest-report.json
  -> 用户复制 latest-summary.md 回复 Issue
  -> compat-settle.yml 校验并回写 generate.yaml -> 验证 NeoForge/Fabric 全量构建 -> 自动开启待审查 PR (审查后可直接合并)
```

## 模块结构

| 模块 | 职责 |
| :--- | :--- |
| `probe-common` | 纯 Java 21 共享库：`ProbeManifest` / `ProbeReport` 模型、`ProbeClassTransformer` (ASM)、`ProbeRuntimeEngine`、`ProbeReportRenderer`、`ProbeRuntime` |
| `compat-probe-analyzer` | 静态分析与结题 CLI (`scan` / `settle`) + 端到端字节码与 PinIn 集成测试 |
| `probe-mc-common` | NeoForge / Fabric 共享的 MC 客户端桥接 (`JechPinyinMatcher`、`ProbedSuffixArray`、`/jechprobe` 指令、自动导出与聊天提示) |
| `probe-coremod-neoforge` | NeoForge `ICoreMod` 字节码注入库 (通过 `jarJar` 打入 `probe-neoforge`) |
| `probe-neoforge` | NeoForge 1.21.1 探针客户端 Mod (`jech_probe`) |
| `probe-fabric` | Fabric 1.21.1 探针客户端 Mod (`jech_probe`，通过 `ProbeMixinPlugin` 链式挂钩，与 JECh 共存) |
| `scripts/compat-probe/` | `parse_issue.py` (解析 Issue Form / 评论指令 / 结题载荷) 与 `resolve_mod.py` (拉取模组 jar) |
| `.github/workflows/compat-probe.yml` | 自助静态扫描 + 探针构建工作流 |
| `.github/workflows/compat-settle.yml` | 自助结题 + `generate.yaml` 更新 + Draft PR 工作流 |

## 游戏内指令 (`/jechprobe`)

- `/jechprobe` 或 `/jechprobe status` — 查看当前探针状态、注入数量和已命中的拼音目标
- `/jechprobe start [label]` — 开启聚焦录制窗口（记录精准窗口内命中）
- `/jechprobe stop` — 结束录制窗口并立即导出报告
- `/jechprobe export` — 导出 `jech-probe/report-*.json` 与 `jech-probe/summary-*.md`（并在聊天栏输出可点击文件路径）
- `/jechprobe mode <active|observe>` — 切换实时启用拼音匹配 (`active`) 或仅观察不改写结果 (`observe`)
- `/jechprobe toggle <id>` — 热开关单个候选目标（排查误伤无需重启）
- `/jechprobe confirm <yes|no> [note]` — 标记游戏内肉眼验证是否生效并立即导出

> 即使玩家未运行任何指令，探针也会被动捕获所有 `pinyinDelta` 命中并在关闭游戏时自动导出 `jech-probe/latest-summary.md`。

## 本地 CLI 用法

```bash
# 1. 静态扫描目标模组 jar
./gradlew :compat-probe-analyzer:run --args="scan \
  --jar /path/to/target-mod.jar \
  --loader neoforge \
  --mc-version 1.21.1 \
  --probe-id local-demo \
  --generate-yaml generate.yaml \
  --mapping-yaml mapping.yaml \
  --out-manifest build/probe-manifest.json \
  --out-report build/static-report.md"

# 2. 构建内嵌该 manifest 的专属探针 Mod
./gradlew :probe-neoforge:build \
  -PjechProbeManifest=$(pwd)/build/probe-manifest.json \
  -PjechProbeId=local-demo

./gradlew :probe-fabric:build \
  -PjechProbeManifest=$(pwd)/build/probe-manifest.json \
  -PjechProbeId=local-demo

# 3. 结算用户导出的报告并更新 generate.yaml
./gradlew :compat-probe-analyzer:run --args="settle \
  --report /path/to/latest-summary.md \
  --generate-yaml generate.yaml \
  --mapping-yaml mapping.yaml \
  --apply \
  --out-summary build/settlement-summary.md"
```
