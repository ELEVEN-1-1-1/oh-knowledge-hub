-- ============================================================
-- JS 教程迁移脚本：174 篇叶子文档 category 分层 + 33 篇 index 文档
-- 执行前请先备份：CREATE TABLE t_kb_personal_doc_bak AS SELECT * FROM t_kb_personal_doc;
-- 用户 ID=1，工作区 ID=1
-- ============================================================

-- ========== 一、index 文档（部分级 3 篇 + 章级 30 篇） ==========

INSERT INTO t_kb_personal_doc (user_id, workspace_id, title, content_md, summary, tags, category, status, created_at, updated_at) VALUES
(1, 1, '01-JavaScript 编程语言', '# JavaScript 编程语言', '语言核心，从零基础到进阶', '教程,JavaScript,目录', '教程/JavaScript', 'PUBLISHED', NOW(), NOW()),
(1, 1, '01-简介', '# 简介', '入门篇：编辑器、控制台、第一段代码', '教程,JavaScript,目录', '教程/JavaScript/01-编程语言', 'PUBLISHED', NOW(), NOW()),
(1, 1, '02-JavaScript 基础知识', '# JavaScript 基础知识', '变量、类型、运算符、分支循环、函数', '教程,JavaScript,目录', '教程/JavaScript/01-编程语言', 'PUBLISHED', NOW(), NOW()),
(1, 1, '03-代码质量', '# 代码质量', '调试、风格、注释、自动化测试', '教程,JavaScript,目录', '教程/JavaScript/01-编程语言', 'PUBLISHED', NOW(), NOW()),
(1, 1, '04-对象：基础知识', '# 对象：基础知识', '对象、this、构造器、可选链', '教程,JavaScript,目录', '教程/JavaScript/01-编程语言', 'PUBLISHED', NOW(), NOW()),
(1, 1, '05-数据类型', '# 数据类型', '数字、字符串、数组、Map/Set、JSON', '教程,JavaScript,目录', '教程/JavaScript/01-编程语言', 'PUBLISHED', NOW(), NOW()),
(1, 1, '06-函数进阶内容', '# 函数进阶内容', '递归、闭包、调度、绑定、装饰器', '教程,JavaScript,目录', '教程/JavaScript/01-编程语言', 'PUBLISHED', NOW(), NOW()),
(1, 1, '07-对象属性配置', '# 对象属性配置', '属性标志、getter/setter', '教程,JavaScript,目录', '教程/JavaScript/01-编程语言', 'PUBLISHED', NOW(), NOW()),
(1, 1, '08-原型，继承', '# 原型，继承', '原型链、F.prototype、内建原型', '教程,JavaScript,目录', '教程/JavaScript/01-编程语言', 'PUBLISHED', NOW(), NOW()),
(1, 1, '09-类', '# 类', 'Class、继承、静态、instanceof、Mixin', '教程,JavaScript,目录', '教程/JavaScript/01-编程语言', 'PUBLISHED', NOW(), NOW()),
(1, 1, '10-错误处理', '# 错误处理', 'try...catch、自定义 Error', '教程,JavaScript,目录', '教程/JavaScript/01-编程语言', 'PUBLISHED', NOW(), NOW()),
(1, 1, '11-Promise，async/await', '# Promise，async/await', '回调、Promise 链、微任务、async', '教程,JavaScript,目录', '教程/JavaScript/01-编程语言', 'PUBLISHED', NOW(), NOW()),
(1, 1, '12-Generator，异步迭代', '# Generator，异步迭代', 'generator、异步迭代', '教程,JavaScript,目录', '教程/JavaScript/01-编程语言', 'PUBLISHED', NOW(), NOW()),
(1, 1, '13-模块', '# 模块', '模块导入导出、动态导入', '教程,JavaScript,目录', '教程/JavaScript/01-编程语言', 'PUBLISHED', NOW(), NOW()),
(1, 1, '14-杂项', '# 杂项', 'Proxy、柯里化、Eval、BigInt', '教程,JavaScript,目录', '教程/JavaScript/01-编程语言', 'PUBLISHED', NOW(), NOW()),
(1, 1, '02-浏览器', '# 浏览器', '浏览器：文档、事件、接口', '教程,JavaScript,目录', '教程/JavaScript', 'PUBLISHED', NOW(), NOW()),
(1, 1, '01-文档', '# 文档', 'DOM 树、遍历、搜索、修改、样式、坐标', '教程,JavaScript,目录', '教程/JavaScript/02-浏览器', 'PUBLISHED', NOW(), NOW()),
(1, 1, '02-事件', '# 事件', '冒泡捕获、委托、鼠标/键盘/指针事件', '教程,JavaScript,目录', '教程/JavaScript/02-浏览器', 'PUBLISHED', NOW(), NOW()),
(1, 1, '03-表单，控件', '# 表单，控件', '表单属性、聚焦、事件', '教程,JavaScript,目录', '教程/JavaScript/02-浏览器', 'PUBLISHED', NOW(), NOW()),
(1, 1, '04-页面生命周期', '# 页面生命周期', 'DOMContentLoaded、脚本加载、事件循环', '教程,JavaScript,目录', '教程/JavaScript/02-浏览器', 'PUBLISHED', NOW(), NOW()),
(1, 1, '05-浏览器杂项', '# 浏览器杂项', '弹窗、跨窗口、点击劫持', '教程,JavaScript,目录', '教程/JavaScript/02-浏览器', 'PUBLISHED', NOW(), NOW()),
(1, 1, '03-其他文章', '# 其他文章', '正则、网络、存储、动画、Web Components', '教程,JavaScript,目录', '教程/JavaScript', 'PUBLISHED', NOW(), NOW()),
(1, 1, '01-二进制数据', '# 二进制数据', 'ArrayBuffer、Blob、File', '教程,JavaScript,目录', '教程/JavaScript/03-其他文章', 'PUBLISHED', NOW(), NOW()),
(1, 1, '02-网络请求', '# 网络请求', 'Fetch、WebSocket、XMLHttpRequest', '教程,JavaScript,目录', '教程/JavaScript/03-其他文章', 'PUBLISHED', NOW(), NOW()),
(1, 1, '03-存储', '# 存储', 'Cookie、LocalStorage、IndexedDB', '教程,JavaScript,目录', '教程/JavaScript/03-其他文章', 'PUBLISHED', NOW(), NOW()),
(1, 1, '04-动画', '# 动画', '贝塞尔、JS/CSS 动画', '教程,JavaScript,目录', '教程/JavaScript/03-其他文章', 'PUBLISHED', NOW(), NOW()),
(1, 1, '05-Web Components', '# Web Components', 'Custom elements、Shadow DOM、模板', '教程,JavaScript,目录', '教程/JavaScript/03-其他文章', 'PUBLISHED', NOW(), NOW()),
(1, 1, '06-正则表达式', '# 正则表达式', '模式、量词、捕获组、前瞻、回溯', '教程,JavaScript,目录', '教程/JavaScript/03-其他文章', 'PUBLISHED', NOW(), NOW());

-- ========== 二、叶子文档 category 迁移 ==========

-- 01-编程语言/01-简介
UPDATE t_kb_personal_doc SET category='教程/JavaScript/01-编程语言/01-简介' WHERE id IN (150,151,152,153,154);
-- 01-编程语言/02-JavaScript 基础知识
UPDATE t_kb_personal_doc SET category='教程/JavaScript/01-编程语言/02-JavaScript 基础知识' WHERE id IN (165,166,167,168,169,180,181,182,183,184,195,196,197,198,199,208,211);
-- 01-编程语言/03-代码质量
UPDATE t_kb_personal_doc SET category='教程/JavaScript/01-编程语言/03-代码质量' WHERE id IN (212,213,214,222,226,227);
-- 01-编程语言/04-对象：基础知识
UPDATE t_kb_personal_doc SET category='教程/JavaScript/01-编程语言/04-对象：基础知识' WHERE id IN (228,229,237,238,242,243,244,252,254);
-- 01-编程语言/05-数据类型
UPDATE t_kb_personal_doc SET category='教程/JavaScript/01-编程语言/05-数据类型' WHERE id IN (257,258,259,267,269,272,273,274,283,284,286);
-- 01-编程语言/06-函数进阶内容
UPDATE t_kb_personal_doc SET category='教程/JavaScript/01-编程语言/06-函数进阶内容' WHERE id IN (288,289,298,299,302,303,304,314,316,317,318);
-- 01-编程语言/07-对象属性配置
UPDATE t_kb_personal_doc SET category='教程/JavaScript/01-编程语言/07-对象属性配置' WHERE id IN (319,328);
-- 01-编程语言/08-原型，继承
UPDATE t_kb_personal_doc SET category='教程/JavaScript/01-编程语言/08-原型，继承' WHERE id IN (331,332,333,334);
-- 01-编程语言/09-类
UPDATE t_kb_personal_doc SET category='教程/JavaScript/01-编程语言/09-类' WHERE id IN (341,346,347,348,349,356,361);
-- 01-编程语言/10-错误处理
UPDATE t_kb_personal_doc SET category='教程/JavaScript/01-编程语言/10-错误处理' WHERE id IN (362,363);
-- 01-编程语言/11-Promise，async/await
UPDATE t_kb_personal_doc SET category='教程/JavaScript/01-编程语言/11-Promise，async/await' WHERE id IN (364,371,376,377,378,379,386,391);
-- 01-编程语言/12-Generator，异步迭代
UPDATE t_kb_personal_doc SET category='教程/JavaScript/01-编程语言/12-Generator，异步迭代' WHERE id IN (392,393);
-- 01-编程语言/13-模块
UPDATE t_kb_personal_doc SET category='教程/JavaScript/01-编程语言/13-模块' WHERE id IN (394,401,406);
-- 01-编程语言/14-杂项
UPDATE t_kb_personal_doc SET category='教程/JavaScript/01-编程语言/14-杂项' WHERE id IN (407,408,409,416,421,422);

-- 02-浏览器/01-文档
UPDATE t_kb_personal_doc SET category='教程/JavaScript/02-浏览器/01-文档' WHERE id IN (423,424,431,436,437,438,439,446,451,452,453);
-- 02-浏览器/02-事件
UPDATE t_kb_personal_doc SET category='教程/JavaScript/02-浏览器/02-事件' WHERE id IN (454,461,464,467,468,469,476,481,482,483,484);
-- 02-浏览器/03-表单，控件
UPDATE t_kb_personal_doc SET category='教程/JavaScript/02-浏览器/03-表单，控件' WHERE id IN (491,496,497,498);
-- 02-浏览器/04-页面生命周期
UPDATE t_kb_personal_doc SET category='教程/JavaScript/02-浏览器/04-页面生命周期' WHERE id IN (499,506,511,512,513,514);
-- 02-浏览器/05-浏览器杂项
UPDATE t_kb_personal_doc SET category='教程/JavaScript/02-浏览器/05-浏览器杂项' WHERE id IN (521,525,527);

-- 03-其他文章/01-二进制数据
UPDATE t_kb_personal_doc SET category='教程/JavaScript/03-其他文章/01-二进制数据' WHERE id IN (528,529,536,541);
-- 03-其他文章/02-网络请求
UPDATE t_kb_personal_doc SET category='教程/JavaScript/03-其他文章/02-网络请求' WHERE id IN (542,543,544,551,556,557,558,559,566,571,572,573);
-- 03-其他文章/03-存储
UPDATE t_kb_personal_doc SET category='教程/JavaScript/03-其他文章/03-存储' WHERE id IN (574,581,586);
-- 03-其他文章/04-动画
UPDATE t_kb_personal_doc SET category='教程/JavaScript/03-其他文章/04-动画' WHERE id IN (587,588,589);
-- 03-其他文章/05-Web Components
UPDATE t_kb_personal_doc SET category='教程/JavaScript/03-其他文章/05-Web Components' WHERE id IN (596,601,602,603,604,611,617);
-- 03-其他文章/06-正则表达式
UPDATE t_kb_personal_doc SET category='教程/JavaScript/03-其他文章/06-正则表达式' WHERE id IN (616,618,619,626,630,632,633,634,641,645,647,648,649,656,659,662,663);

-- ========== 三、验证 ==========
-- SELECT category, COUNT(*) FROM t_kb_personal_doc WHERE deleted=0 GROUP BY category ORDER BY category;
