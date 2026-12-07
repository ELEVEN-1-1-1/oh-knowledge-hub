-- ============================================================
-- JS 教程分层归并（二期示范）：正则表达式一章
-- 目标结构：教程/JavaScript（书）→ 教程/JavaScript/正则表达式（章）→ 叶子（段4）
-- 执行前备份：CREATE TABLE t_kb_personal_doc_bak AS SELECT * FROM t_kb_personal_doc;
-- ============================================================

-- ========== 一、章 index 文档 ==========
INSERT INTO t_kb_personal_doc
(user_id, workspace_id, title, content_md, summary, tags, category, status, created_at, updated_at)
VALUES
(1, 1, '正则表达式', '# 正则表达式', '模式、量词、捕获组、前瞻、回溯', '教程,JavaScript,正则', '教程/JavaScript/正则表达式', 'PUBLISHED', NOW(), NOW());

-- ========== 二、17 篇叶子迁移（编号前缀保持学习顺序） ==========

-- 模式（Patterns）和修饰符（flags）
UPDATE t_kb_personal_doc SET category='教程/JavaScript/正则表达式/01-模式和修饰符' WHERE id=616;
-- Unicode：修饰符 "u" 和类 \p{...}
UPDATE t_kb_personal_doc SET category='教程/JavaScript/正则表达式/02-Unicode 修饰符 u' WHERE id=618;
-- 字符类
UPDATE t_kb_personal_doc SET category='教程/JavaScript/正则表达式/03-字符类' WHERE id=619;
-- 锚点：字符串开始 ^ 和末尾 $
UPDATE t_kb_personal_doc SET category='教程/JavaScript/正则表达式/04-锚点' WHERE id=626;
-- 锚点 ^ $ 的多行模式，修饰符 "m"
UPDATE t_kb_personal_doc SET category='教程/JavaScript/正则表达式/05-多行模式' WHERE id=630;
-- 词边界：\b
UPDATE t_kb_personal_doc SET category='教程/JavaScript/正则表达式/06-词边界' WHERE id=632;
-- 转义，特殊字符
UPDATE t_kb_personal_doc SET category='教程/JavaScript/正则表达式/07-转义特殊字符' WHERE id=633;
-- 集合和范围 [...]
UPDATE t_kb_personal_doc SET category='教程/JavaScript/正则表达式/08-集合和范围' WHERE id=634;
-- 量词 +, *, ? 和 {n}
UPDATE t_kb_personal_doc SET category='教程/JavaScript/正则表达式/09-量词' WHERE id=641;
-- 贪婪量词和惰性量词
UPDATE t_kb_personal_doc SET category='教程/JavaScript/正则表达式/10-贪婪和惰性量词' WHERE id=645;
-- 捕获组
UPDATE t_kb_personal_doc SET category='教程/JavaScript/正则表达式/11-捕获组' WHERE id=647;
-- 模式中的反向引用：\N 和 \k<name>
UPDATE t_kb_personal_doc SET category='教程/JavaScript/正则表达式/12-反向引用' WHERE id=648;
-- 选择 (OR) |
UPDATE t_kb_personal_doc SET category='教程/JavaScript/正则表达式/13-选择 OR' WHERE id=649;
-- 前瞻断言与后瞻断言
UPDATE t_kb_personal_doc SET category='教程/JavaScript/正则表达式/14-前瞻后瞻断言' WHERE id=656;
-- 灾难性回溯
UPDATE t_kb_personal_doc SET category='教程/JavaScript/正则表达式/15-灾难性回溯' WHERE id=659;
-- 粘性修饰符 "y"，在位置处搜索
UPDATE t_kb_personal_doc SET category='教程/JavaScript/正则表达式/16-粘性修饰符 y' WHERE id=662;
-- 正则表达式和字符串的方法
UPDATE t_kb_personal_doc SET category='教程/JavaScript/正则表达式/17-字符串方法' WHERE id=663;

-- ========== 三、验证 ==========
-- SELECT category, COUNT(*) FROM t_kb_personal_doc WHERE deleted=0 AND category LIKE '教程/JavaScript/正则表达式%' GROUP BY category;
-- 期望：章 index 1 行（category=教程/JavaScript/正则表达式）+ 17 行叶子
