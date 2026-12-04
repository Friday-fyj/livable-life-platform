# 宜居生活服务平台

一个基于 Redis 的高并发生活服务平台后端，涵盖商铺浏览、优惠券秒杀、探店笔记（博客）、关注与 Feed 流、点赞、签到等功能。

## 技术栈

| 类别 | 技术 |
| --- | --- |
| 基础框架 | Spring Boot 2.3、MyBatis-Plus 3.4 |
| 数据存储 | MySQL、Redis（StringRedisTemplate） |
| 分布式 | Redisson 分布式锁、Lua 脚本 |
| 工具 | Hutool、Lombok |

## 核心功能与 Redis 实践

| 模块 | 实现要点 |
| --- | --- |
| 商铺缓存 | 缓存穿透（缓存空值）、缓存击穿（互斥锁 / 逻辑过期）两种方案，`CacheClient` 统一封装 |
| 缓存一致性 | 先更新数据库、再删除缓存 |
| 优惠券秒杀 | Lua 脚本判断库存与一人一单，Redis 阻塞队列异步下单削峰 |
| 分布式锁 | 基于 `SET NX EX + Lua` 的 `SimpleRedisLock`，以及 Redisson 的 `lock/unlock` 与看门狗机制 |
| 全局唯一 ID | `RedisIdWorker`：时间戳 + Redis 自增序列 |
| 探店笔记 | 发布、点赞（SortedSet 实现点赞排行与去重） |
| Feed 流 | 关注推送（推模式，Timeline 收件箱）、滚动分页 |
| 共同关注 | Redis Set 交集 |
| 用户签到 | BitMap 签到 + 连续签到统计 |
| 附近商铺 | Redis GEO 按距离检索 |

## 项目结构

```
src/main/java/com/yiju
├── controller    # 接口层：商铺、优惠券、订单、博客、关注、用户等
├── service       # 业务接口与实现（impl）
├── mapper        # MyBatis-Plus Mapper
├── entity        # 数据库实体
├── dto           # 传输对象（Result 统一返回、UserDTO 等）
├── config        # Redisson、拦截器注册、MyBatis 配置、全局异常
└── utils         # 缓存封装、分布式锁、ID 生成器、登录拦截器等
src/main/resources
├── application.yaml         # 主配置（数据库、Redis）
├── application-node1/2.yaml # 双节点部署（8081/8082）
├── seckill.lua / unlock.lua # 秒杀与解锁脚本
├── mapper/                  # MyBatis XML
└── db/yiju.sql              # 数据库初始化脚本
```

## 快速开始

### 环境要求

- JDK 8+
- MySQL 5.7+
- Redis

### 步骤

1. **初始化数据库**：创建名为 `yiju` 的数据库并执行 `src/main/resources/db/yiju.sql`

   ```sql
   CREATE DATABASE yiju CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
   ```

2. **配置密钥**：仓库内 [application.yaml](src/main/resources/application.yaml) 通过占位符读取数据库与 Redis 密码，本地任选其一：

   - 设置环境变量 `MYSQL_PASSWORD`、`REDIS_PASSWORD`
   - 在项目根目录新建 `config/application.yaml`（已被 `.gitignore` 排除，不会提交）：

     ```yaml
     MYSQL_PASSWORD: '你的数据库密码'
     REDIS_PASSWORD: '你的Redis密码'
     ```

3. **启动应用**：默认激活 `node1`（端口 8081），运行 `YiJuApplication` 即可；双节点部署可切换 `node2`（端口 8082）

4. **前端**：将前端静态资源部署到 Nginx，将 `/api` 反向代理到后端节点（参考配置见下）

   ```nginx
   location / {
       root  /path/to/frontend;
       index index.html;
   }
   location /api {
       rewrite /api(/.*) $1 break;
       proxy_pass http://backend;
   }
   ```

## 接口约定

统一返回结构 `Result`：

```json
{
  "success": true,
  "data": {},
  "errorMsg": null
}
```

主要接口前缀：`/shop`、`/shop-type`、`/voucher`、`/voucher-order`、`/blog`、`/follow`、`/user`
