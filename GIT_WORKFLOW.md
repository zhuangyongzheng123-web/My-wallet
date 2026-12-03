# Git 工作流（My wallet · 自用钱包）

轻量规范，目标是：UI 改造期间多人（多 Worker）并行、互不覆盖、随时可回退。只约束真正会出问题的地方，不引入流程仪式。

仓库：`https://github.com/zhuangyongzheng123-web/My-wallet.git`
基线：`54e8c72`（上游花有谱 v0.5.114 源码导入）

## 1. 分支模型

| 分支 | 角色 | 谁能写 |
| --- | --- | --- |
| `main` | 稳定分支，随时可构建发布 | 只有用户本人，且只接受 `ui-redesign` 的合并 |
| `ui-redesign` | UI 改造集成分支 | 协调者（AI）检查后代为合并；Worker 不直接推 |
| `ui/<task>` | 单个可验证任务的短分支，如 `ui/home-balance-card`、`ui/delete-danger-color` | 该任务的 Worker |

规则：

- 分支名小写、连字符分隔、`ui/` 前缀，一眼看出任务。
- 一个任务一条分支，任务完成即合入 `ui-redesign`，分支保留到合并后删除。
- 禁止两个 Worker 同时检出同一条可写分支。需要并行就在不同分支 + 不同 Worktree。
- 禁止直接提交到 `main`，禁止把任务分支直接合进 `main`。
- 已有分支 `zhuangyongzheng123-web/gulper` 及其 Worktree 目前空闲（与基线同提交、无改动），不分配给新任务前先由用户决定保留或删除。

## 2. Worktree

每个并行任务一个独立 Worktree，路径放在仓库之外：

```
C:/Users/Mr.zhuang/orca/workspaces/My wallet/<task>
```

- 一个 Worktree 对应一条分支、一个任务、一个 Worker。
- 新建：`git worktree add <path> -b ui/<task> ui-redesign`
- 收尾：`git worktree remove <path>`（分支已合并后）
- 禁止在同一个 Worktree 目录里切换成别人的分支继续写。
- Worktree 列表：`git worktree list`

## 3. 提交

- 每完成一个可验证的小任务提交一次：改完能解释"改了什么、怎么验证的"。
- 提交信息用英文，格式 `type(scope): summary`，例如：
  - `fix(home): hide sub-cent merchant noise from ledger list`
  - `style(accounts): use danger color for delete confirmation`
  - `docs: add git workflow`
  - type 常用：`feat` `fix` `style` `refactor` `docs` `chore` `test`
- 提交前自查：
  - `git status --short` 与 `git diff --staged` 逐一看过；
  - 只包含本任务相关文件，不混入无关格式化、无关文件；
  - 不提交构建产物、日志、真实账本数据。
- 不提交：`build/`、`.gradle/`、`.tools/`、`output/`、`artifacts/`、`local.properties`、任何 `.db` / 备份 ZIP / 截图原始数据 / 密钥。
- 不提交 `.impeccable/` 下的运行时目录（`questions/`、`mocks/`、`review/`、critique 快照）；`PRODUCT.md`、`DESIGN.md`、`.impeccable/config.json`、`.impeccable/surfaces/` 应纳入版本控制（需调整 `.gitignore`，见 §7）。

## 4. 审查与合并

1. Worker 在自己的 `ui/<task>` 分支提交完成，报告：分支名、提交哈希、改动清单、验证方式。
2. 协调者检查：
   - `git log --oneline ui-redesign..ui/<task>` 与 `git diff ui-redesign...ui/<task>`；
   - 编译通过：`./gradlew :app:assembleDebug`（需本机 Android SDK；只改 CSS/JS 时仍跑一次，确认 assets 打包正常）；
   - 相关界面回归：`app/src/androidTest` 中对应测试，或按任务说明逐屏核对；
   - 没有夹带无关修改、没有删除既有业务功能。
3. 检查通过后合入集成分支：`git switch ui-redesign && git merge --no-ff ui/<task>`。
4. `ui-redesign` 稳定（构建通过 + 首页/账单/统计/账户/设置逐屏回归）后，**由用户批准**再合入 `main`：
   `git switch main && git merge --no-ff ui-redesign`
5. 合入 `main` 后推送：`git push origin main`。不推送未经批准的 `main` 变更。

## 5. 回退

- 已合入但有问题：`git revert <merge-or-commit>`，保留历史，不在共享分支改写历史。
- 任务分支还没合并：直接放弃该分支（`git branch -D ui/<task>`），不影响 `ui-redesign`。
- `ui-redesign` 整体不可用：从 `main` 重新开一条分支重来，不重置共享分支。
- 需要改写历史时（极少）：必须用户明确批准，且执行前先 `git tag backup-<date>` 并推送 tag。
- 禁止（除非用户明确批准）：`git reset --hard`、`git clean -fd`、`git push --force`、删除远程分支。

## 6. 数据安全

- 真实账本数据、导出备份、原始支付截图、API Key、密码、签名文件一律不进仓库。
- 不擅自改数据库结构、不执行数据迁移；确需改动时先备份设备数据（应用内 ZIP 备份）并拿到用户批准。
- 不删除既有业务功能。移除或替换功能属于产品决策，先问用户。
- 任何可能影响现有数据的操作（清库、改表、批量重写记录）先备份并获批准。

## 7. 待用户确认的收尾动作

以下动作都还没执行：

1. `git tag baseline-0.5.114 54e8c72` 并推送，作为改造前的可回退锚点。
2. 从 `main` 创建 `ui-redesign` 分支并推送。
3. 提交 `PRODUCT.md`（目前未跟踪）。
4. ~~修改 `.gitignore`~~ 已完成：整目录忽略的 `.impeccable/` 换成只忽略本地运行时与 `config.local.json`。
5. 决定 `zhuangyongzheng123-web/gulper` Worktree 的去留。

## 8. 命令速查

```bash
# 开工
git switch main && git pull --ff-only
git worktree add "C:/Users/Mr.zhuang/orca/workspaces/My wallet/<task>" -b ui/<task> ui-redesign

# 提交
git status --short
git diff --staged
git commit -m "fix(scope): summary"

# 合并
git switch ui-redesign && git merge --no-ff ui/<task> && ./gradlew :app:assembleDebug

# 回退
git revert <commit>
```
