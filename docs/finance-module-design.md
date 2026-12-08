# 伴生式智能中枢 — 金融板块设计方案

> 版本：1.0
> 日期：2026-07-03
> 状态：草案
> 作者：秋水 / Hanako

---

## 一、背景与目标

### 1.1 为什么要做

伴生式智能中枢目前覆盖了知识管理、对话记忆、健康数据同步三个感知域。用户持有多个基金仓位，期望系统根据市场板块资金流向，每日生成调仓建议，并严格按照用户设定的权重规则约束输出。

这不是量化交易系统——它不执行交易、不追求毫秒级响应。它做的是"每天收盘后，把市场在说什么、你的仓位怎么样、该往哪调整这三个问题给出一份有条理的回答"。

### 1.2 核心目标

| 目标 | 描述 |
|------|------|
| 数据感知 | 收盘后自动拉取板块资金流向 + 基金净值 |
| 仓位对标 | 将基金持仓映射到行业板块，计算当前暴露度 |
| 信号分析 | 连续资金流向趋势提取，区分趋势与噪声 |
| 约束执行 | 用户自定义权重规则（硬上限/硬下限/浮动区间/最大回撤） |
| 建议输出 | LLM 驱动的自然语言调仓建议，附带数据依据 |
| 知识沉淀 | 每日建议作为 DRAFT 文档入库，可回溯、可检索 |

### 1.3 不是做什么

- 不是自动交易系统——不调券商 API，不执行任何买卖操作
- 不是秒级实时监控——日频更新，收盘后触发
- 不是个股推荐——聚焦板块级别资金流向，不做个股择时

---

## 二、系统架构

### 2.1 总览

```
┌─────────────────────────────────────────────────────────┐
│                    金融板块 (finance)                      │
│                                                           │
│  ┌──────────────────┐    ┌───────────────────────────┐   │
│  │  外部数据源       │    │       核心服务层            │   │
│  │                    │    │                           │   │
│  │  东方财富 API ────┼───→│  EastMoneyClient           │   │
│  │  (板块资金流向)    │    │  (HttpClient 拉取板块流)    │   │
│  │                    │    │                           │   │
│  │  天天基金 API ────┼───→│  TianTianFundClient        │   │
│  │  (基金净值/持仓)   │    │  (HttpClient 拉取净值)      │   │
│  │                    │    │                           │   │
│  └──────────────────┘    │  FinanceSyncTask            │   │
│                           │  @Scheduled 收盘后触发      │   │
│                           │                           │   │
│                           │  SectorFlowAnalyzer         │   │
│                           │  资金流向趋势分析           │   │
│                           │                           │   │
│                           │  PortfolioCalculator        │   │
│                           │  持仓-板块暴露度计算        │   │
│                           │                           │   │
│                           │  RuleEngine                 │   │
│                           │  权重约束验证              │   │
│                           │                           │   │
│                           │  AdvisoryGenerator          │   │
│                           │  LLM 驱动调仓建议生成      │   │
│                           │                           │   │
│                           │  FinanceReportFormatter     │   │
│                           │  Markdown 格式化输出       │   │
│                           │                           │   │
│  ┌──────────────────┐    └───────────────────────────┘   │
│  │  用户配置          │                                    │
│  │  - 基金持仓列表    │                                    │
│  │  - 板块-基金映射   │                                    │
│  │  - 权重规则        │                                    │
│  │  - cron 表达式     │                                    │
│  └──────────────────┘                                    │
└─────────────────────────────────────────────────────────┘
```

### 2.2 与现有架构的对接

延续 Health 模块的成熟模式：

| 现有模块 | 金融板块对应 | 复用/新建 |
|----------|-------------|----------|
| `KbProperties.Health` | `KbProperties.Finance` | 新建配置类 |
| `HealthDataSyncTask` | `FinanceSyncTask` | 新建定时任务 |
| `HealthRecord` entity | `FundHolding` / `SectorFlowRecord` entity | 新建实体 |
| `HuaweiHealthClient` | `EastMoneyClient` / `TianTianFundClient` | 新建数据客户端 |
| `HealthReportFormatter` | `FinanceReportFormatter` | 新建格式化器 |
| `HealthSummary` | `PortfolioSnapshot` / `SectorFlowBatch` | 新建 DTO |
| `KbPersonalDoc` (DRAFT) | 复用，写入每日调仓建议 | 直接复用 |
| `LlmClient` | 复用，生成调仓建议 | 直接复用 |
| `ConfigController` | 扩展，增加金融配置端点 | 扩展现有 |
| `prompts/` 模板目录 | `prompts/finance_advisory.md` | 新建 prompt 模板 |

---

## 三、数据模型

### 3.1 板块资金流记录 — `t_sector_flow`

```sql
CREATE TABLE t_sector_flow (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    trade_date    DATE          NOT NULL COMMENT '交易日期',
    sector_code   VARCHAR(32)   NOT NULL COMMENT '板块代码（东方财富 DC 代码）',
    sector_name   VARCHAR(64)   NOT NULL COMMENT '板块名称',
    sector_type   VARCHAR(16)   NOT NULL DEFAULT 'industry' COMMENT '板块类型: industry/concept',
    pct_change    DECIMAL(8,4)  COMMENT '涨跌幅（%）',
    close_index   DECIMAL(12,2) COMMENT '收盘指数',
    net_amount    DECIMAL(20,2) COMMENT '主力净流入（元）',
    net_rate      DECIMAL(8,4)  COMMENT '主力净流入占比（%）',
    lg_amount     DECIMAL(20,2) COMMENT '大单净流入（元）',
    lg_rate       DECIMAL(8,4)  COMMENT '大单净流入占比（%）',
    elg_amount    DECIMAL(20,2) COMMENT '超大单净流入（元）',
    elg_rate      DECIMAL(8,4)  COMMENT '超大单净流入占比（%）',
    md_amount     DECIMAL(20,2) COMMENT '中单净流入（元）',
    sm_amount     DECIMAL(20,2) COMMENT '小单净流入（元）',
    top_stock     VARCHAR(32)   COMMENT '主力净流入最大股',
    rank          INT           COMMENT '当日排名',
    created_at    DATETIME      DEFAULT CURRENT_TIMESTAMP,

    UNIQUE KEY uk_date_sector (trade_date, sector_code),
    INDEX idx_trade_date (trade_date),
    INDEX idx_sector_name (sector_name)
) COMMENT '板块资金流向日数据';
```

### 3.2 基金持仓 — `t_fund_holding`

```sql
CREATE TABLE t_fund_holding (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id         BIGINT        NOT NULL COMMENT '用户 ID',
    fund_code       VARCHAR(16)   NOT NULL COMMENT '基金代码',
    fund_name       VARCHAR(128)  NOT NULL COMMENT '基金名称',
    fund_type       VARCHAR(32)   COMMENT '基金类型: index/active/etf',
    hold_shares     DECIMAL(16,2) NOT NULL COMMENT '持有份额',
    cost_nav        DECIMAL(10,4) COMMENT '成本净值',
    total_cost      DECIMAL(16,2) COMMENT '持有成本（份额×成本净值）',
    current_nav     DECIMAL(10,4) COMMENT '最新单位净值',
    current_value   DECIMAL(16,2) COMMENT '当前市值',
    profit_pct      DECIMAL(8,4)  COMMENT '盈亏比例（%）',
    status          VARCHAR(16)   DEFAULT 'ACTIVE' COMMENT 'ACTIVE/REDEEMED',
    created_at      DATETIME      DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    INDEX idx_user (user_id),
    INDEX idx_fund_code (fund_code)
) COMMENT '用户基金持仓';
```

### 3.3 基金-板块映射 — `t_fund_sector_map`

```sql
CREATE TABLE t_fund_sector_map (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    fund_code     VARCHAR(16)  NOT NULL COMMENT '基金代码',
    sector_code   VARCHAR(32)  NOT NULL COMMENT '板块代码',
    sector_name   VARCHAR(64)  NOT NULL COMMENT '板块名称',
    weight        DECIMAL(8,4) NOT NULL COMMENT '板块在基金中的权重（0-1）',
    data_source   VARCHAR(32)  DEFAULT 'manual' COMMENT 'manual / llm_parsed / fund_report',
    report_date   DATE         COMMENT '数据来源日期（季报日期等）',
    created_at    DATETIME     DEFAULT CURRENT_TIMESTAMP,
    updated_at    DATETIME     DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    UNIQUE KEY uk_fund_sector (fund_code, sector_code),
    INDEX idx_fund_code (fund_code),
    INDEX idx_sector_code (sector_code)
) COMMENT '基金持仓板块映射表';
```

### 3.4 权重规则 — `t_allocation_rule`

```sql
CREATE TABLE t_allocation_rule (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id         BIGINT        NOT NULL COMMENT '用户 ID',
    rule_type       VARCHAR(32)   NOT NULL COMMENT '规则类型: HARD_MAX / HARD_MIN / FLOAT_BAND / DRAWDOWN / PREFERENCE',
    sector_code     VARCHAR(32)   COMMENT '板块代码（NULL 表示全局规则）',
    sector_name     VARCHAR(64)   COMMENT '板块名称',
    param_name      VARCHAR(32)   NOT NULL COMMENT '参数名: max_pct / min_pct / float_up / float_down / max_drawdown / target_pct',
    param_value     DECIMAL(8,4)  NOT NULL COMMENT '参数值',
    priority        INT           DEFAULT 0 COMMENT '优先级，数值越大越优先',
    enabled         TINYINT(1)    DEFAULT 1 COMMENT '是否启用',
    created_at      DATETIME      DEFAULT CURRENT_TIMESTAMP,
    updated_at      DATETIME      DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,

    INDEX idx_user (user_id),
    INDEX idx_sector (sector_code)
) COMMENT '资产配置权重规则';
```

### 3.5 每日调仓建议 — `t_daily_advisory`

```sql
CREATE TABLE t_daily_advisory (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id         BIGINT        NOT NULL COMMENT '用户 ID',
    advice_date     DATE          NOT NULL COMMENT '建议日期',
    content_md      MEDIUMTEXT    NOT NULL COMMENT '调仓建议 Markdown',
    summary         VARCHAR(512)  COMMENT '一句话摘要',
    confidence      VARCHAR(16)   COMMENT '置信度: HIGH/MEDIUM/LOW',
    sector_signals  JSON          COMMENT '板块信号快照（JSON）',
    portfolio_snap  JSON          COMMENT '持仓快照（JSON）',
    action_count    INT           DEFAULT 0 COMMENT '建议调整动作数',
    doc_id          BIGINT        COMMENT '对应 KbPersonalDoc 的 ID',
    created_at      DATETIME      DEFAULT CURRENT_TIMESTAMP,

    INDEX idx_user_date (user_id, advice_date),
    INDEX idx_doc_id (doc_id)
) COMMENT '每日调仓建议记录';
```

### 3.6 实体类设计（Java）

沿用现有项目实体风格：

```
entity/
  FundHolding.java        → @TableName("t_fund_holding")
  SectorFlowRecord.java   → @TableName("t_sector_flow")
  FundSectorMap.java      → @TableName("t_fund_sector_map")
  AllocationRule.java     → @TableName("t_allocation_rule")
  DailyAdvisory.java      → @TableName("t_daily_advisory")
```

每个 entity 对应一个 mapper，风格与 `LlmConfigMapper` 一致（MyBatis-Plus BaseMapper + 少量自定义查询）。

### 3.7 DTO 设计

```
dto/
  SectorFlowBatch.java     # 单日全部板块资金流数据集合
  PortfolioSnapshot.java   # 当前持仓快照（按板块聚合后的暴露度）
  SectorExposure.java      # 单个板块的暴露度（code, name, 市值, 占比%）
  AdvisoryResult.java      # LLM 生成的调仓建议 DTO（摘要+详情+动作列表）
```

---

## 四、核心流程

### 4.1 每日主流程（定时任务触发）

```
T+0 15:30 (收盘后 30 分钟)
         │
         ▼
FinanceSyncTask.sync()
         │
    ┌────┴────┐
    ▼         ▼
拉取板块流    拉取基金净值
(EastMoney)  (天天基金)
    │         │
    └────┬────┘
         ▼
   SectorFlowAnalyzer
   - 读取近 N 日板块流数据
   - 计算连续净流入/流出天数
   - 计算 5/10/20 日累计净流入
   - 输出: Map<板块, Signal>
         │
         ▼
   PortfolioCalculator
   - 读取用户持仓 (FundHolding)
   - 读取基金-板块映射 (FundSectorMap)
   - 计算各板块暴露度
   - 与目标配置对比
   - 输出: PortfolioSnapshot + 偏离度
         │
         ▼
   RuleEngine
   - 读取 AllocationRule
   - 对 PortfolioSnapshot 做约束检查
   - 标记触线项 (超上限/跌破下限/回撤超阈值)
   - 输出: List<RuleViolation>
         │
         ▼
   AdvisoryGenerator (LLM)
   - 组装 prompt:
     ├─ 板块资金流趋势
     ├─ 当前持仓快照 + 目标配置
     ├─ 规则约束 + 触线项
     └─ 输出格式要求
   - 调用 LlmClient.chatSync()
   - 输出: 自然语言调仓建议
         │
         ▼
   FinanceReportFormatter
   - 格式化 Markdown
   - 写入 DailyAdvisory 表
   - 写入 KbPersonalDoc (DRAFT, category="金融")
         │
         ▼
   完成 (约 2~5 秒 LLM 推理 + 数据拉取)
```

### 4.2 板块流趋势分析算法

不追求复杂模型，基于规则做信号分级：

```
信号等级定义:
  STRONG_BUY   → 连续 3 日主力净流入, 5 日累计 > 10 亿
  BUY          → 当日主力净流入 > 阈值, 但连续日数 < 3
  NEUTRAL      → 当日净流入在 [-阈值, 阈值] 区间
  SELL         → 当日主力净流出 > 阈值, 但连续日数 < 3
  STRONG_SELL  → 连续 3 日主力净流出, 5 日累计 < -10 亿

阈值: 可按板块规模动态计算，或设为固定 5000万
```

```java
// SectorFlowAnalyzer 伪代码
public Map<String, Signal> analyze(LocalDate tradeDate) {
    // 1. 拉取近 20 个交易日的板块流数据
    List<SectorFlowRecord> flows = flowMapper.selectByDateRange(
        tradeDate.minusDays(20), tradeDate);

    // 2. 按板块分组，计算连续日数 + 累计净额
    Map<String, Signal> signals = new HashMap<>();
    groups.forEach((sectorCode, flowList) -> {
        int consecutiveDays = countConsecutiveDays(flowList, "in");
        BigDecimal total20d = flowList.stream()
            .map(SectorFlowRecord::getNetAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);

        Signal s = Signal.evaluate(consecutiveDays, total20d);
        signals.put(sectorCode, s);
    });

    return signals;
}
```

### 4.3 持仓-板块暴露度计算

```
输入:
  用户持仓: FundHolding[fundCode="005827", shares=10000, nav=1.93]

  基金-板块映射:
    t_fund_sector_map:
      005827, 白酒   , 0.30
      005827, 食品饮料, 0.25
      005827, 消费   , 0.20
      005827, 其他   , 0.25

计算:
  005827 总市值 = 10000 × 1.93 = 19300
  白酒板块暴露 = 19300 × 0.30 = 5790
  食品饮料暴露  = 19300 × 0.25 = 4825
  ...

聚合 (假设多只基金):
  白酒总计: 5790 + 8200 (来自另一只基) = 13990
  总持仓市值: 50000

  白酒占比: 13990 / 50000 = 27.98%

输出: PortfolioSnapshot {
  totalValue: 50000,
  exposures: {
    白酒:  { value: 13990, pct: 27.98 },
    食品饮料: { value: 8250,  pct: 16.50 },
    ...
  }
}
```

---

## 五、配置层

### 5.1 application.yml 新增配置

```yaml
oh:
  kb:
    # 金融板块配置
    finance:
      # cron: 收盘后 30 分钟触发（交易日），非交易日可做静态检查
      cron: "0 30 15 * * 1-5"

      # 数据源配置
      eastmoney:
        base-url: "https://push2.eastmoney.com/api/qt/clist/get"
        enable-cache: true
        cache-ttl-minutes: 10

      tiantian-fund:
        base-url: "http://fundgz.1234567.com.cn/js"
        enable-cache: true

      # 分析参数
      analysis:
        signal-lookback-days: 20        # 信号回顾窗口（交易日）
        strong-signal-consecutive: 3    # 强信号需要连续天数
        net-inflow-threshold: 50000000   # 净流入判定阈值（元）
        enable-weekly-report: true      # 是否生成周报

      # LLM 调仓建议
      advisory:
        model: ${FINANCE_MODEL:}           # 留空则走 LlmClient 默认
        max-actions: 5                     # 单次最多建议操作数
        include-reasoning: true            # 是否包含推理过程
        temperature: 0.1                   # 低温度，保证确定性
```

### 5.2 KbProperties 新增内部类

```java
@Data
public static class Finance {
    private String cron = "0 30 15 * * 1-5";
    private EastMoney eastmoney = new EastMoney();
    private TiantianFund tiantianFund = new TiantianFund();
    private Analysis analysis = new Analysis();
    private Advisory advisory = new Advisory();

    @Data
    public static class EastMoney {
        private String baseUrl = "https://push2.eastmoney.com/api/qt/clist/get";
        private boolean enableCache = true;
        private int cacheTtlMinutes = 10;
    }

    @Data
    public static class TiantianFund {
        private String baseUrl = "http://fundgz.1234567.com.cn/js";
        private boolean enableCache = true;
    }

    @Data
    public static class Analysis {
        private int signalLookbackDays = 20;
        private int strongSignalConsecutive = 3;
        private long netInflowThreshold = 50_000_000L;
        private boolean enableWeeklyReport = true;
    }

    @Data
    public static class Advisory {
        private String model; // null → use default
        private int maxActions = 5;
        private boolean includeReasoning = true;
        private double temperature = 0.1;
    }
}
```

---

## 六、服务层设计

### 6.1 包结构

```
service/finance/
  EastMoneyClient.java           # 东方财富板块流 HTTP 客户端
  TianTianFundClient.java        # 天天基金净值 HTTP 客户端
  FinanceSyncTask.java           # 定时任务编排入口
  SectorFlowAnalyzer.java        # 资金流向趋势分析
  PortfolioCalculator.java       # 持仓-板块暴露度计算
  RuleEngine.java                # 权重规则验证引擎
  AdvisoryGenerator.java         # LLM 调仓建议生成
  FinanceReportFormatter.java    # Markdown 报告格式化
```

### 6.2 EastMoneyClient

```java
/**
 * 东方财富板块资金流向数据拉取。
 *
 * 数据源: push2.eastmoney.com 公开接口
 * 数据更新: 交易日盘中实时更新，收盘后有终值
 * 调用时机: 收盘后（15:00+）拉取当日终值
 *
 * 反爬约束: 东方财富有 IP 频率限制，同一 IP 短时间内多次请求会被临时封禁。
 * 本客户端通过单次请求获取全部板块 + 缓存 10 分钟来避免触发频率限制。
 */
@Component
public class EastMoneyClient {

    /**
     * 拉取当日全部行业板块资金流向。
     * @return 板块流列表，按主力净流入降序排列
     */
    public List<SectorFlowRecord> fetchIndustryFlow(String tradeDate) {
        // GET push2.eastmoney.com/api/qt/clist/get
        //   ?pn=1 & pz=100
        //   & po=1 & np=1
        //   & fltt=2 & invt=2
        //   & fid=f62          ← 按主力净流入排序
        //   & fs=m:90+t2       ← 行业板块过滤
        //   & fields=f12,f14,f2,f3,f62,f66,f69,f184,f66,f72,f74,f78,f128,f136
        //
        // 返回 JSON → 解析 → List<SectorFlowRecord>
        // 字段映射: f12=板块代码, f14=板块名称, f3=涨跌幅,
        //           f62=主力净流入, f184=主力净占比, f66=超大单, f72=大单
    }

    /**
     * 拉取概念板块（可选）。
     * fs=m:90+t3  → 概念板块
     */
    public List<SectorFlowRecord> fetchConceptFlow(String tradeDate) { ... }
}
```

### 6.3 TianTianFundClient

```java
/**
 * 天天基金净值数据拉取。
 *
 * 数据源: fundgz.1234567.com.cn 公开接口 (JSONP → 解析 JSON)
 * 更新频率: 交易日 9:30-15:00 约每分钟更新估算净值，15:00 后更新为真实净值
 * 调用时机: 收盘后调用获取确定净值
 */
@Component
public class TianTianFundClient {

    /**
     * 获取单只基金实时净值。
     * @return FundNav { code, name, navDate, unitNav, estimatedNav, pctChange }
     */
    public FundNav fetchNav(String fundCode) {
        // GET http://fundgz.1234567.com.cn/js/{fundCode}.js
        // 返回: jsonpgz({"fundcode":"001186","name":"富国文体健康","dwjz":"1.9300",
        //                "gsz":"1.9187","gszzl":"-0.58","gztime":"2022-09-21 15:00"});
        // 剥离 jsonpgz(...) → 解析 JSON
    }

    /**
     * 批量获取用户持仓基金净值。
     */
    public Map<String, FundNav> fetchNavBatch(List<String> fundCodes) {
        // 并发 + 限流 (间隔 200ms)
    }
}
```

### 6.4 FinanceSyncTask（定时任务入口）

```java
/**
 * 金融数据定时同步 + 调仓建议生成。
 *
 * 模仿 HealthDataSyncTask 的模式：拉取 → 分析 → 格式化 → 入库。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FinanceSyncTask {

    private final EastMoneyClient eastMoney;
    private final TianTianFundClient fundClient;
    private final SectorFlowAnalyzer flowAnalyzer;
    private final PortfolioCalculator portfolioCalc;
    private final RuleEngine ruleEngine;
    private final AdvisoryGenerator advisoryGen;
    private final FinanceReportFormatter formatter;

    private final FundHoldingMapper holdingMapper;
    private final SectorFlowRecordMapper flowMapper;
    private final DailyAdvisoryMapper advisoryMapper;
    private final KbPersonalDocMapper docMapper;

    @Scheduled(cron = "${oh.kb.finance.cron:0 30 15 * * 1-5}")
    public void sync() {
        String date = LocalDate.now().toString();
        log.info("[FinanceSync] 开始 {} 的金融数据同步", date);

        try {
            // 1. 拉取数据
            List<SectorFlowRecord> flows = eastMoney.fetchIndustryFlow(date);
            flowMapper.insertBatch(flows); // 幂等：UNIQUE KEY 防重复

            List<FundHolding> holdings = holdingMapper.findByUserId(1L);
            Map<String, BigDecimal> navMap = fundClient.fetchNavBatch(
                holdings.stream().map(FundHolding::getFundCode).toList());

            // 2. 更新持仓市值
            holdings.forEach(h -> {
                FundNav nav = navMap.getOrDefault(h.getFundCode(), null);
                if (nav != null) {
                    h.setCurrentNav(nav.getUnitNav());
                    h.setCurrentValue(h.getHoldShares().multiply(nav.getUnitNav()));
                }
            });
            holdingMapper.updateBatch(holdings);

            // 3. 分析
            Map<String, Signal> signals = flowAnalyzer.analyze(date);
            PortfolioSnapshot snapshot = portfolioCalc.calculate(holdings);
            List<AllocationRule> rules = ruleEngine.getRules(1L);
            List<RuleViolation> violations = ruleEngine.check(snapshot, rules);

            // 4. LLM 生成建议
            String advisory = advisoryGen.generate(signals, snapshot, rules, violations);

            // 5. 格式化并持久化
            String contentMd = formatter.format(date, signals, snapshot, violations, advisory);

            // 6. 写入 KbPersonalDoc（DRAFT）
            KbPersonalDoc doc = new KbPersonalDoc();
            doc.setUserId(1L);
            doc.setWorkspaceId(1L);
            doc.setTitle("调仓建议 " + date);
            doc.setContentMd(contentMd);
            doc.setSummary(formatter.summarize(violations));
            doc.setTags("金融,调仓,基金,板块流向");
            doc.setCategory("金融");
            doc.setStatus("DRAFT");
            doc.setSourceSessionId(-1L);
            docMapper.insert(doc);

            // 7. 写入 DailyAdvisory
            DailyAdvisory record = new DailyAdvisory();
            record.setUserId(1L);
            record.setAdviceDate(LocalDate.now());
            record.setContentMd(contentMd);
            record.setSummary(formatter.summarize(violations));
            record.setDocId(doc.getId());
            advisoryMapper.insert(record);

            log.info("[FinanceSync] {} 调仓建议已入库，docId={}", date, doc.getId());

        } catch (Exception e) {
            log.error("[FinanceSync] 同步失败: {}", e.getMessage(), e);
        }
    }
}
```

### 6.5 RuleEngine

```java
/**
 * 权重规则引擎 — 纯确定性逻辑，不做 AI 推理。
 *
 * 规则从 t_allocation_rule 表加载，按 priority 排序执行。
 * 输出: 哪些板块偏离了目标配置、偏离多少、是否需要调仓。
 */
@Component
public class RuleEngine {

    /**
     * 检查持仓快照是否违反权重规则。
     */
    public List<RuleViolation> check(PortfolioSnapshot snapshot,
                                      List<AllocationRule> rules) {
        List<RuleViolation> violations = new ArrayList<>();

        for (AllocationRule rule : rules) {
            if (!rule.getEnabled()) continue;
            SectorExposure exp = snapshot.getExposure(rule.getSectorCode());
            BigDecimal currentPct = exp != null ? exp.getPct() : BigDecimal.ZERO;

            switch (rule.getRuleType()) {
                case "HARD_MAX" -> {
                    if (currentPct.compareTo(rule.getParamValue()) > 0) {
                        violations.add(new RuleViolation(rule,
                            currentPct.subtract(rule.getParamValue()), "OVER"));
                    }
                }
                case "HARD_MIN" -> {
                    if (currentPct.compareTo(rule.getParamValue()) < 0) {
                        violations.add(new RuleViolation(rule,
                            rule.getParamValue().subtract(currentPct), "UNDER"));
                    }
                }
                case "FLOAT_BAND" -> {
                    // 目标值 ± 浮动范围
                    BigDecimal upper = rule.getParamValue()
                        .add(rule.getFloatUp());
                    BigDecimal lower = rule.getParamValue()
                        .subtract(rule.getFloatDown());
                    if (currentPct.compareTo(upper) > 0) { ... }
                    if (currentPct.compareTo(lower) < 0) { ... }
                }
                case "DRAWDOWN" -> {
                    // 回撤检查：当前市值 vs 成本
                    if (exp.getDrawdownPct().compareTo(rule.getParamValue()) > 0) {
                        violations.add(new RuleViolation(rule, null, "DRAWDOWN"));
                    }
                }
                case "PREFERENCE" -> {
                    // 偏好：记录偏离但不强约束
                    BigDecimal diff = currentPct.subtract(rule.getParamValue()).abs();
                    if (diff.compareTo(new BigDecimal("0.05")) > 0) {
                        violations.add(new RuleViolation(rule, diff, "DEVIATION"));
                    }
                }
            }
        }
        return violations;
    }
}
```

### 6.6 AdvisoryGenerator（LLM Prompt 设计）

```java
/**
 * LLM 驱动调仓建议生成器。
 *
 * 复用现有 LlmClient.chatSync()，不新增 LLM 通道。
 * 输入结构化数据，输出自然语言建议。
 */
@Component
@RequiredArgsConstructor
public class AdvisoryGenerator {

    private final LlmClient llmClient;
    private final PromptTemplates prompts;

    public String generate(Map<String, Signal> signals,
                           PortfolioSnapshot snapshot,
                           List<AllocationRule> rules,
                           List<RuleViolation> violations) {

        String systemPrompt = prompts.load("finance_advisory");

        // 组装 user message（结构化数据 → 自然语言描述）
        String userMessage = buildUserMessage(signals, snapshot, rules, violations);

        return llmClient.chatSync(systemPrompt, userMessage);
    }

    private String buildUserMessage(...) {
        return """
            ## 今日市场信号
            
            %s
            
            ## 当前持仓
            
            %s
            
            ## 目标配置规则
            
            %s
            
            ## 偏离情况（触线项）
            
            %s
            
            ## 任务
            
            基于以上数据，生成今日调仓建议。要求：
            1. 不超过 %d 条建议
            2. 每条建议包含：方向（增/减/不动）、板块、幅度、理由
            3. 调仓后不得违反任何硬性规则
            4. 考虑资金流向的持续性，单日异动不应急反应
            """.formatted(
                formatSignals(signals),
                formatPortfolio(snapshot),
                formatRules(rules),
                formatViolations(violations),
                maxActions
            );
    }
}
```

### 6.7 Prompt 模板 — `prompts/finance_advisory.md`

```markdown
你是我的私人资产配置顾问。你的任务是基于每日市场板块资金流向数据、
我的当前基金持仓，以及我设定的权重规则，生成一份调仓建议。

## 你的角色

- 分析资金流向的持续趋势,区分趋势和单日噪声
- 对照我的目标配置，找出需要调整的板块
- 严格遵守我定的权重规则（硬上限不可突破、硬下限必须满足）
- 建议应具体可操作：明确增配/减配哪个板块、大约幅度、具体理由
- 保持克制：今天没什么需要调整的时候，就说"维持现状"，不要为了说点什么而编建议

## 输出格式

```markdown
## 调仓建议 - {日期}

### 市场资金流向概况
{2-3句总结今日资金动向}

### 偏离检查
| 板块 | 当前占比 | 目标占比 | 偏离 | 状态 |
|------|---------|---------|------|------|

### 调仓建议
1. **[增配/减配]** {板块}：从 {当前}% 调至约 {目标}%，幅度约 {幅度}%
   - 信号依据：
   - 规则依据：

2. ...

### 风险提示
{必要的风险说明}
```

## 注意事项
- 基金是 T+1/T+2 确认的，你的建议是中长期配置指导，不是短线交易信号
- 板块资金流数据的滞后性：今天的数据反映的是今天的市场情绪，调仓操作是明天或后天
- 如果某个板块连续多日资金流出但未触及回撤上限，可以提前提示风险但不强制减仓
- 涉及指数基金时建议更具体，因为板块映射更精确；主动型基金则给出方向性建议
```

---

## 七、API 层

### 7.1 ConfigController 扩展

在现有 `ConfigController` 中增加金融配置端点：

```
GET  /api/config/finance/status    → 返回当前持仓快照 + 最近调仓建议
POST /api/config/finance/holdings  → 管理基金持仓 (增/删/改)
POST /api/config/finance/rules     → 管理权重规则
POST /api/config/finance/mapping   → 管理基金-板块映射
POST /api/config/finance/sync      → 手动触发一次同步（调试用）
```

### 7.2 独立的 FinanceController

```
GET  /api/finance/advisory/latest  → 最近一次调仓建议
GET  /api/finance/advisory/history → 历史调仓建议列表
GET  /api/finance/flow/today       → 今日板块资金流
GET  /api/finance/portfolio/current→ 当前持仓快照
```

---

## 八、前端设计

### 8.1 页面结构

在左侧导航新增"金融"菜单项，包含两个子页面：

```
金融
├── 持仓仪表盘 (FinanceDashboard.vue)
│   ├── 持仓总览卡片 (总市值/总盈亏/板块分布饼图)
│   ├── 板块资金流热力图
│   └── 最近调仓建议摘要
│
└── 调仓建议 (AdvisoryPanel.vue)
    ├── 历史建议时间线
    ├── 每期建议详情（Markdown 渲染）
    └── 调仓动作统计
```

### 8.2 设置页扩展

在现有 `SettingsView.vue` 中新增"金融配置"标签页：

```
LLM 配置 | 健康配置 | 金融配置 ← 新增
                      ├── 基金持仓管理 (表格 + 添加/删除)
                      ├── 板块映射编辑
                      ├── 权重规则配置
                      └── 同步设置 (cron 表达式)
```

### 8.3 组件树

```
views/
  FinanceDashboard.vue
    components/
      PortfolioSummaryCard.vue       # 持仓总览卡片
      SectorFlowHeatmap.vue          # 板块资金流热力图
      LatestAdvisoryCard.vue         # 最新建议摘要卡片

  AdvisoryPanel.vue
    components/
      AdvisoryTimeline.vue           # 建议时间线
      AdvisoryDetail.vue             # 单条建议全文（Markdown）

  FinanceSettings.vue (嵌入 SettingsView)
    components/
      HoldingManager.vue             # 持仓表格
      RuleEditor.vue                 # 规则编辑器
      MappingEditor.vue              # 基金-板块映射编辑器
```

---

## 九、分阶段实施计划

### Phase 1：数据底座（预计 1-2 天）

| 任务 | 产出 |
|------|------|
| 建表 DDL | `db/schema_finance.sql` |
| Entity + Mapper | 5 个 entity + 5 个 mapper |
| `KbProperties.Finance` | 配置类 + `application.yml` |
| `EastMoneyClient` | 板块资金流拉取 + 解析 |
| `TianTianFundClient` | 基金净值拉取 + 解析 |
| 单元测试 | 数据拉取正确性验证 |

**验收标准**：手动调用 `POST /api/config/finance/sync`，能拉取当日板块流数据写入 `t_sector_flow`。

### Phase 2：分析核心（预计 1-2 天）

| 任务 | 产出 |
|------|------|
| `SectorFlowAnalyzer` | 趋势分析 + 信号分级 |
| `PortfolioCalculator` | 持仓-板块暴露度计算 |
| `RuleEngine` | 规则引擎 + 偏离检测 |
| 手动录入一只基金的持仓 + 映射 | 功能联调用 |

**验收标准**：手动触发 sync，日志输出完整的信号分析结果和持仓偏离度。

### Phase 3：LLM 集成（预计 1 天）

| 任务 | 产出 |
|------|------|
| `AdvisoryGenerator` | LLM 调仓建议生成 |
| `prompts/finance_advisory.md` | Prompt 模板 |
| `FinanceReportFormatter` | Markdown 格式化 |
| `FinanceSyncTask` | 完整链路编排 |
| 写入 `KbPersonalDoc` | 调仓建议作为 DRAFT 入库 |

**验收标准**：手动触发 sync，知识库中出现一条 category="金融" 的 DRAFT 文档，内容为结构化的调仓建议。

### Phase 4：前端 + 定时（预计 1-2 天）

| 任务 | 产出 |
|------|------|
| `FinanceDashboard.vue` | 持仓仪表盘 |
| `AdvisoryPanel.vue` | 调仓建议时间线 |
| `FinanceSettings.vue` | 持仓/规则/映射管理 |
| `FinanceController` | API 端点 |
| `FinanceSyncTask` 配置 | cron 表达式 + 交易日判断 |
| 非交易日跳过逻辑 | 周末/节假日不触发 |

**验收标准**：前端能看到持仓仪表盘、历史调仓建议；设置页可以管理持仓和规则。

---

## 十、风险与约束

### 10.1 数据源稳定性

| 风险 | 缓解措施 |
|------|---------|
| 东方财富变更接口/加反爬 | 用 HTTP referer + User-Agent 模拟浏览器；接口变更时走 AKShare 备选 |
| 天天基金接口限流 | 单次请求间隔 200ms；错误时指数退避重试 |
| 非交易日(周末/节假日) | 新增中国交易日历工具类，非交易日跳过全部同步 |

### 10.2 模型准确度

| 风险 | 缓解措施 |
|------|---------|
| 基金-板块映射不精确 | 指数基金直接映射，主动基金标注"估算"；允许手动调整 |
| 季报持仓滞后 | `t_fund_sector_map.data_source` 字段标注来源 + 报告日期，提示时效性 |
| LLM 输出量化幻觉 | system prompt 约束输出格式 + temperature 降到 0.1 + 规则引擎结果作为硬约束传入 |
| 单日异动误判为趋势 | 连续 3 日才标记为 STRONG，单日仅标记为中性偏多/偏空 |

### 10.3 安全与合规

- 所有调仓建议标记为"仅供参考，不构成投资建议"
- 系统不接入任何券商 API，不执行交易
- API Key / Secret 不存储于前端，通过 AES 加密存数据库（复用现有 `AesEncryptor`）

---

## 十一、后续扩展方向（不纳入一期）

1. **周报/月报自动生成**：基于一周/一个月的信号积累做趋势总结
2. **回测功能**：基于历史资金流数据验证规则的有效性
3. **多用户支持**：当前设计已预留 `user_id`，扩展至多用户时只需前端隔离
4. **概念板块支持**：除了行业板块，跟踪概念板块（AI、新能源、军工等）的资金流
5. **个股暴露度推测**：通过 LLM 解析基金季报十大持仓推算板块权重（目前手动维护）
6. **移动端推送**：交易日收盘后通过 Bridge 推送调仓建议摘要
7. **情绪指数集成**：除资金流外，整合龙虎榜、融资融券等情绪指标


---
> 实施状态：**未实现**。当前代码无金融模块（FinanceController/Service），本文件为设计草案。
