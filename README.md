# AI ERP

面向中小企业业务流程的开源 ERP 原型，包含进销存、财务、组织权限、审批和 AI 助手等模块。项目持续开发中，功能范围和已知限制请查看 [`docs/ERP_MODULE_MAP.md`](docs/ERP_MODULE_MAP.md) 与 [`docs/KNOWN_ISSUES.md`](docs/KNOWN_ISSUES.md)。

## 功能概览

- 采购、销售、库存与财务业务流程
- 组织、角色、权限、审计记录和数据范围
- Flyway 数据库迁移与 MySQL 持久化
- AI 助手、结构化意图和受控业务工具
- Web 控制台和 UniApp 微信小程序
- Docker Compose 开发环境与 GitHub Actions 检查

## 技术栈

- 后端：Java 17、Spring Boot 3、MyBatis-Plus
- 数据库：MySQL 8、Flyway
- Web 控制台：Spring Boot 静态资源
- 小程序：Vue 3、UniApp

## 快速启动

1. 安装 JDK 17、Maven 3.9+、Docker Compose。
2. 复制 `.env.example` 为 `.env`，设置 `MYSQL_PASSWORD`、`MYSQL_ROOT_PASSWORD` 和随机生成的 `JWT_SECRET`。
3. 启动数据库和 Redis：

   ```powershell
   docker compose up -d mysql redis
   ```

4. 首次使用时，按 [`docs/DEVELOPMENT_SETUP.md`](docs/DEVELOPMENT_SETUP.md) 创建集成测试库并运行迁移。
5. 构建后端：

   ```powershell
   .\scripts\build.ps1
   ```

Docker Compose 也包含后端和 Nginx 服务；完整启动前请先配置 `.env`。小程序源码位于 `miniapp/`，安装依赖后可按 `miniapp/package.json` 中的命令构建。

## 配置与安全

真实密钥、数据库口令和第三方 API 凭据只通过环境变量或本地 `.env` 文件提供。不要提交 `.env`、生产数据、备份或截图。公开安全问题请按 [`SECURITY.md`](SECURITY.md) 处理。

## 许可证

本项目采用 MIT License，详见 [`LICENSE`](LICENSE)。
