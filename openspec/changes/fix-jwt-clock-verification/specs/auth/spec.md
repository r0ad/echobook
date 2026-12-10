# Spec Delta

## ADDED Requirements

### Requirement: token 过期判定使用统一时间源

系统 SHALL 使用签发 token 时所用的同一时钟判定其是否过期；同一固定时钟内签发并在有效期内校验的 token，MUST 通过校验，不随真实系统日期漂移。

#### Scenario: 固定时钟下有效期内校验通过

- **WHEN** 以固定时钟签发有效期 7 天的 token，并在同一固定时钟加 1 天时校验
- **THEN** 校验通过，返回签发时的用户 id 与邮箱
- **AND** 结果不受运行当天真实日期影响

#### Scenario: 超过有效期的固定时钟校验失败

- **WHEN** 以固定时钟签发有效期 7 天的 token，并在同一固定时钟加 8 天时校验
- **THEN** 返回 `EB-40102`，不执行任何业务逻辑
