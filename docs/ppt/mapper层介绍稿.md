# mapper 层介绍稿（录屏口播）

> 适用：第二幕代码讲解第 7 节 · 约 2 分钟
> 操作：在 IDEA 里展开 `com.oh.knowledgehub.mapper` 包，先整体滑一遍，再逐个点开有自定义方法的文件

---

## 开场（包展开，30 秒）

「这个包是数据访问层，15 个 Mapper，每个对应一张数据库表。先看整体：**绝大多数接口是空的，只有一行 extends BaseMapper**。这不是没写完，这是 MyBatis-Plus 的核心机制：只要继承 BaseMapper，单表增删改查的能力全部免费继承，selectById、insert、updateById、deleteById、selectList 全都有，一行代码都不用写。15 张表的基础操作，就这样被九行空接口覆盖掉了。」

## 那复杂一点的查询怎么办？三种方式（1 分钟）

「不满足于单表 CRUD 的查询，项目用了三种方式，我各指一个例子。

**第一种：注解 SQL，直接写在接口方法上。** 点开 UserMapper 看：

```java
@Select("SELECT * FROM t_user WHERE username = #{username}")
User findByUsername(@Param("username") String username);
```

一条 SQL 一行注解，简单查询不用建 XML 文件。注意 #{username} 是预编译占位符，MyBatis 会参数化执行，天然防 SQL 注入。登录查用户就是走这个方法。

AiSessionMapper 里有两个 @Update 也值得看一眼：touchLastActive 更新会话最后活跃时间，incrementTokens 原子累加 token 数，用 `total_tokens = total_tokens + #{tokens}` 而不是先查后改，避免并发覆盖。

**第二种：动态 SQL，处理条件不固定的场景。** 点开 MemoryFactMapper 看 findByAnyTag：

```java
@Select("<script>" +
        "SELECT DISTINCT m.* FROM t_memory_fact m WHERE m.user_id = #{userId} " +
        "AND m.tag IN " +
        "<foreach collection='tags' item='t' open='(' separator=',' close=')'>#{t}</foreach>" +
        "</script>")
List<MemoryFact> findByAnyTag(@Param("userId") Long userId, @Param("tags") List<String> tags);
```

这个 <script> 标签是 MyBatis 的动态 SQL：tags 列表的长度不固定，用 foreach 动态拼 IN 子句。这是唯一需要动到 SQL 语法的场景，项目里只有这一处。

**第三种：条件构造器，业务层拼 SQL。** 这才是项目的主流。回顾一下前面看过的代码：SearchService 里查图谱边用 `new LambdaQueryWrapper<KbDocEdge>().in(KbDocEdge::getSrcDocId, topIds)`，ToolRouter 里查健康周报用 `.between(...)` 和 `.orderByAsc(...)`。LambdaQueryWrapper 用 Java 方法引用代替字符串列名，编译期就能检查字段名对错，也完全避免字符串拼接注入。项目里 80% 的条件查询走这条路，SQL 根本不用手写。」

## 亮点案例：HealthDailyMapper（30 秒）

「点开 HealthDailyMapper，它有几个聚合查询。看 calcBaselineRestingHr：

```java
@Select("SELECT AVG(resting_hr) FROM t_health_daily WHERE user_id = #{userId} AND resting_hr IS NOT NULL")
Double calcBaselineRestingHr(Long userId);
```

一个 AVG 聚合，算出这个用户的历史平均静息心率。这个值在 ToolRouter 的 getTodayHealth 里被用上：系统查今天的健康数据时，同时算你的基线，然后告诉模型「你的静息心率 62，比基线 58 高一点」。**一条 SQL 就实现了'对比历史基线'的智能感**，这个设计很轻巧。」

## 收尾（20 秒）

「总结 mapper 层：BaseMapper 承包单表 CRUD，注解 SQL 处理简单查询，动态 SQL 处理复杂条件，LambdaQueryWrapper 覆盖业务拼装，四种方式各司其职。数据访问层薄如纸，SQL 的复杂度被合理地分摊掉了。这也呼应整个系统的哲学：能靠框架解决的，绝不多写一行代码。」
