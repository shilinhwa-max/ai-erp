# AI-ERP 开发环境搭建（DEVELOPMENT_SETUP）

> 对应任务：`AI-ERP 整体开发建议与详细实施流程` §3 步骤 0.2
> 验收标准：新开发者按本文档可在**干净环境**完成构建并启动

---

## 1. 前置依赖

| 组件 | 版本 | 用途 | 校验命令 |
|---|---|---|---|
| JDK | 17 | 后端编译与运行 | `java -version` |
| Maven | 3.9+ | 后端构建 | `mvn -v` |
| MySQL | 8.0 | 后端运行与数据库集成测试 | `mysql --version` |
| Node（仅小程序） | 18+ | 小程序构建 | `node -v` |
| Docker（可选） | 任意 | 启动本地 MySQL/Redis | `docker -v` |

**不需要**：Redis（项目不强依赖）、微信开发者工具（服务端开发不需要）。

---

## 2. 首次拉取

```powershell
git clone <repo-url> "AI ERP"
cd "AI ERP"
```

---

## 3. 配置环境变量

```powershell
Copy-Item .env.example .env
```

`.env` **不会**进入版本库（已在 `.gitignore`）。必填项：

```dotenv
# 生成随机 JWT 密钥（二选一）
JWT_SECRET=<openssl rand -base64 48 的输出>
# PowerShell:
#   $b=New-Object byte[] 48; [Security.Cryptography.RandomNumberGenerator]::Fill($b);
#   [Convert]::ToBase64String($b)

MYSQL_PASSWORD=<你的本地 MySQL 密码>
MYSQL_ROOT_PASSWORD=<本地 MySQL 容器的 root 密码>
```

> **A04 强制约束**：`JWT_SECRET` 缺失、为空、或等于已公开的开发默认值时，
> 应用会**直接拒绝启动**并打印错误原因。这是刻意设计，不要用默认值绕过。

---

## 4. 准备数据库

```powershell
# 使用 .env 中的配置启动本地 MySQL 与 Redis
docker compose up -d mysql redis
```

Docker Compose 会自动创建业务库 `aierp` 和应用账号。测试默认使用独立库 `aierp_dsl_it`，需在容器中额外创建并授权：

```powershell
docker compose exec mysql mysql -uroot -p
```

登录后执行：

```sql
CREATE DATABASE aierp_dsl_it DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_unicode_ci;
GRANT ALL PRIVILEGES ON aierp_dsl_it.* TO 'aierp'@'%';
FLUSH PRIVILEGES;
```

若使用本机安装的 MySQL，创建业务库、测试库与账号（Flyway 只管表结构，不建库）：

```sql
CREATE DATABASE aierp DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE DATABASE aierp_dsl_it DEFAULT CHARSET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'aierp'@'localhost' IDENTIFIED BY '你的密码';
GRANT ALL PRIVILEGES ON aierp.* TO 'aierp'@'localhost';
GRANT ALL PRIVILEGES ON aierp_dsl_it.* TO 'aierp'@'localhost';
FLUSH PRIVILEGES;
```

Flyway 迁移在应用启动时**自动执行**（当前迁移到 V32），无需手工运行。
测试配置通过 `AIERP_TEST_DB` 选择测试库，默认值为 `aierp_dsl_it`；测试会在该库中运行 Flyway 迁移。

---

## 5. 构建

```powershell
.\scripts\build.ps1            # 完整：clean → compile → test → package
.\scripts\build.ps1 -Clean     # 先 clean
.\scripts\build.ps1 -SkipTests # 仅在需要单独验证构建时跳过测试
```

或手工：

```powershell
# 确保 JDK 17 和 Maven 3.9+ 已加入 PATH；也可通过 JAVA_HOME/MAVEN_HOME 指定安装目录
mvn -B clean package
```

---

## 6. 启动

```powershell
.\scripts\start-dev.ps1
```

脚本会依次完成：启动 MySQL（若未运行）→ 读取或生成 `.env` 中的 `JWT_SECRET` → 编译 → 后台启动 → 轮询 `/api/health` 直到 UP。

**安全说明**：密钥通过**环境变量继承**传给子进程，**不会**出现在命令行参数中
（命令行可被 `wmic process` 等读取，会造成密钥泄露）。

启动成功后：

| 地址 | 用途 |
|---|---|
| http://localhost:8080/console.html | 控制台（含经营总览工作台） |
| http://localhost:8080/doc.html | API 文档（Knife4j） |
| http://localhost:8080/api/health | 健康检查 |

停止：`Get-Process java | Stop-Process -Force`

---

## 7. 首个管理员

空库首次启动时，`DataInitializer` 会：

1. 创建组织、ADMIN/OPERATOR 角色与权限点
2. 生成**随机 20 位一次性密码**的管理员账号
3. **仅在启动日志中输出一次**
4. 标记 `must_change_password=1`

从日志中取出凭据：

```powershell
Select-String -Path spring-boot.log -Pattern "初始密码"
```

登录后系统**强制**改密（未改密前所有业务接口返回 403），改密后方可正常使用。

若需指定初始密码（仅限受控环境）：

```dotenv
AIERP_ADMIN_USERNAME=admin
AIERP_ADMIN_INITIAL_PASSWORD=<你的密码>
```

---

## 8. 测试账号

| 账号 | 角色 | 数据域 | 用途 |
|---|---|---|---|
| `admin` | ADMIN | 1 全部 | 全功能 |
| `op01` | OPERATOR | 2 本部门 | 权限回归对照 |

密码通过 `.env` 提供：

```dotenv
AIERP_ADMIN_USERNAME=admin
AIERP_ADMIN_PASSWORD=...
AIERP_OP_USERNAME=op01
AIERP_OP_PASSWORD=...
```

脚本会自动读取 `.env`，无需硬编码。

---

## 9. 验证环境是否就绪

```powershell
# 权限矩阵回归（21 项：401/403/200 + DSL 注入防护）
.\scripts\run_security_regression.ps1

# 控制台 UI 浏览器级 smoke（-Suite home|panes|views|fininv|all，共 94 项；首次自动装 playwright）
# fininv/all 会先用 mysql 客户端重置财务夹具（AR 基线 300+500 未清、清理历史 smoke 收据），
# 可用 -SkipFinanceReset 跳过；-MySQLBin/-DbName/-DbUser/-DbPassword 可覆盖连接参数
.\scripts\run-ui-smoke.ps1 -Suite all

# AI DSL 评测（金标准回归）
.\scripts\run_eval.ps1

# 密钥 fail-fast 自检
$env:JWT_SECRET=$null
mvn -B spring-boot:run   # 期望：拒绝启动并打印 "启动被拒绝"
```

---

## 10. 常见失败原因

| 现象 | 原因 | 处理 |
|---|---|---|
| 启动报 `启动被拒绝，必需安全配置不满足` | `JWT_SECRET` 缺失/为默认值 | 见 §3 |
| 启动报 `aierp.jwt.secret 仍是已公开的开发默认值` | 使用了旧文档里的示例密钥 | 重新生成随机密钥 |
| `Communications link failure` | MySQL 未启动或端口/密码不符 | 见 §4，检查 `.env` |
| `Unknown database 'aierp'` | 未建库 | 见 §4 的 `CREATE DATABASE` |
| 登录后所有接口 403 + 提示改密 | 首次登录未改密 | 调 `POST /api/auth/change-password` |
| AI 对话返回 502 | 未配置 `DEEPSEEK_API_KEY` | 经营控制台「AI 助手 → 模型设置」填写 Base URL/API Key/模型并保存（即时生效，无需重启，支持拉取模型与测试连接）；也可在 `.env` 配置后重启；其余功能不受影响 |
| 端口 8080 被占用 | 已有实例在跑 | `Get-Process java | Stop-Process -Force` |
| 编译找不到 `JAVA_HOME` | 新 shell 未继承环境变量 | 见 §5 |

---

## 11. 小程序端（可选）

```powershell
cd miniapp
npm install
npm run dev:mp-weixin     # 产物在 dist/dev/mp-weixin
```

用微信开发者工具导入该目录。真机调试需把 `miniapp/utils/request.js` 的
`API_BASE` 改为电脑局域网 IP（微信真机无法访问 `localhost`）。

语音功能需在微信公众平台后台添加「微信同声传译」插件（`manifest.json` 已配置）。

---

## 12. CI

`.github/workflows/ci.yml` 定义 3 个 Job：

| Job | 内容 |
|---|---|
| `build` | JDK17 编译 + 测试 + 打包 |
| `secret-scan` | 私钥/`.env`/默认密钥扫描（A03 持续执行） |
| `migration` | 空库执行 Flyway 至仓库最高迁移版本 + **A04 fail-fast 自检** |

CI 为每次构建和迁移生成临时 JWT 密钥，不需要配置真实凭据。

---

*对应 `PROJECT_BASELINE.md`、`FEATURE_TRACEABILITY.md`、`KNOWN_ISSUES.md`。*
