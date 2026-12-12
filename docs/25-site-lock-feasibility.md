# 25 · T5 站点锁定可行性勘察

> 结论先行：**应用侧可实现，不需要 fork 补丁**。依据是 `ConfigBuilder.routeRules` 的规则顺序完全由应用拼装，而 sing-box 的 route 规则是"首条命中即生效"。

## 1. 现有顺序（`core/kernel/.../config/ConfigBuilder.kt`）

```
sniff
  → ads            (reject)
  → perApp         (package_name)
  → packs          (订阅规则包)
  → lan            (本机网段直连)
  → userRules      (用户规则，按用户排序)
  → mainland       (仅 BYPASS_MAINLAND)
  → final          (preset 决定的默认出口)
```

每条都是 `linkedMapOf("matcher" to ..., "action" to ..., "outbound" to ...)`，`routeRules` 返回的就是这个列表。

## 2. 锁规则插在哪

**sniff 之后、ads 之前**：

```
sniff
  → siteLock       ← 新增
  → ads
  → ...
```

理由：

- `sniff` 必须第一：没有它，域名类 matcher 拿不到 SNI/Host，锁规则永远不会命中（这正是广告规则曾经失效的原因）。
- 锁规则必须在 ads/perApp/packs/lan/userRules/preset/final **之前**：首条命中即生效，所以它同时压过"Direct 预设"和"final = direct"。
- 锁规则形如 `{"domain_suffix": [...], "action": "route", "outbound": "<nodeTag>"}`，与现有用户规则的 `PROXY` 分支完全同构，不引入新动作类型。

## 3. 需要新做的三件应用侧的事

1. **锁模型**：`SiteLock(domainSuffixes, nodeKey)`，`nodeKey` 用"同名 + 同地址端口"而不是 node id——订阅刷新后 id 会变，定义不会。
2. **解析**：生成配置时把 `nodeKey` 解析成当前配置里的 outbound tag。解析不到（节点被删/换了订阅）时**失败关闭**：发一条 `reject` 而不是放行。放行等于锁失效且用户不知道。
3. **Kill Switch 联动**：隧道不在时应用生成的是阻断配置，锁的域名要在那份配置里也发 `reject`。这是同一份规则生成器的另一条分支，不涉及内核改动。

## 4. 风险与取舍（需要在实现前定）

| 风险 | 说明 | 建议 |
|---|---|---|
| 锁压过 per-app 直连 | 用户给某 App 设了直连，但该 App 访问被锁域名 | 锁优先，符合"绝不直连"的语义；在 UI 里写明 |
| 锁定节点不在当前配置 | 换订阅、删节点 | 失败关闭（reject），并在锁列表上标红 |
| 一条锁覆盖多个域名后缀 | 预设七项各带一组 | 一条规则一个后缀列表，不按服务拆条 |
| 规则数量 | 7 个预设 × 若干后缀 | 合并成一条 `domain_suffix` 列表，最多 7 条 |

## 5. 预设七项（已实现）

Claude / ChatGPT / Gemini / Grok / Perplexity / DeepSeek / Cursor。集中表在
`core/model/SiteLockPresets.kt`，每项带 `domains`（域名后缀）与 `cidrs`
（运营商公开的地址段，能确认归属的才列）。地址段用于无 SNI 的兜底：字面 IP、
ECH/DoH、或 sniff 超时的连接仍会被 `ip_cidr` 规则命中，不会落到 `final` 直连。
预设按"地址段属于该服务自己"取舍，不把整个 CDN 段算进去。

新增锁时点预设 chip 即把该项的域名与地址段填进输入框，再选节点保存；锁的
`domains` 列同时承载两类目标，由 `SiteLockRules` 按形状拆成 `domain_suffix`
与 `ip_cidr` 两条规则，不需要新表或迁移。

## 6. 结论

- 不需要改内核、不需要 fork 补丁。
- 工作量集中在：锁模型 + 解析 + 规则头部插入 + Kill Switch 分支 + UI（列表、增删、状态）。
- 建议实现顺序：模型与规则生成（可单测）→ Kill Switch 分支 → UI。

## 7. 已定案

锁定节点不可用时**阻断（reject）**。实现还补了两点：改名后按 server+port
重新匹配（name 只用于同端点消歧，仍歧义则 fail closed）；被锁节点作为额外
outbound 发进配置，不依赖当前选中节点，换节点不会解除锁。
