<!-- deep-ptc:project-cards v1 next=R2,F2,Q1 -->
# Project cards

> Maintained by Deep PTC in DeepSeek Harness: edit in a Deep PTC conversation, view 特点卡片 / Project cards.
> User-approved settings guide this project. Features and requirements are records that can be checked and corrected.

## BBS 适配基线
<!-- card id=bbs kind=setting category=stack rev=1 updated=2026-11-26T16:56:00.804Z -->

- **R1** 各 Minecraft 构建目标的 BBS 适配按对应游戏版本的编译 jar 与运行 jar 验证；缺少对应版本的基线时，将该目标记为待验证。


## Implemented features / 已实现功能
<!-- card id=features kind=features rev=1 updated=2026-11-26T17:13:20.337Z -->

- **F1** MC 1.20.1 可用 -Pbbs_version=2.8 选择 BBS 2.8 迁移构建。Gradle 校验固定基线 jar 的 SHA-256，编译和开发运行共用该依赖，产物与运行目录独立。Fabric 元数据限定 MC 1.20.1 和 BBS 2.8-1.20.1，Addon API 门槛为 3。上游接口迁移、完整编译与客户端验证待完成。
