-- ============================================================
-- JS 教程分层归并（补全 24 章，正则章已单独迁移）
-- 结构：教程/JavaScript（书）→ 教程/JavaScript/章名（章 index）→ 节-NN（叶子）
-- 执行前备份：CREATE TABLE t_kb_personal_doc_bak2 AS SELECT * FROM t_kb_personal_doc;
-- ============================================================

-- ========== 一、24 章 index 文档 ==========
INSERT INTO t_kb_personal_doc
(user_id, workspace_id, title, content_md, summary, tags, category, status, created_at, updated_at)
VALUES
(1, 1, '01-简介', '# 简介', '入门篇：编辑器、控制台、第一段代码', '教程,JavaScript', '教程/JavaScript/简介', 'PUBLISHED', NOW(), NOW()),
(1, 1, '02-JavaScript 基础知识', '# JavaScript 基础知识', '变量、类型、运算符、分支循环、函数', '教程,JavaScript', '教程/JavaScript/JavaScript 基础知识', 'PUBLISHED', NOW(), NOW()),
(1, 1, '03-代码质量', '# 代码质量', '调试、风格、注释、自动化测试', '教程,JavaScript', '教程/JavaScript/代码质量', 'PUBLISHED', NOW(), NOW()),
(1, 1, '04-对象：基础知识', '# 对象：基础知识', '对象、this、构造器、可选链', '教程,JavaScript', '教程/JavaScript/对象：基础知识', 'PUBLISHED', NOW(), NOW()),
(1, 1, '05-数据类型', '# 数据类型', '数字、字符串、数组、Map/Set、JSON', '教程,JavaScript', '教程/JavaScript/数据类型', 'PUBLISHED', NOW(), NOW()),
(1, 1, '06-函数进阶内容', '# 函数进阶内容', '递归、闭包、调度、绑定、装饰器', '教程,JavaScript', '教程/JavaScript/函数进阶内容', 'PUBLISHED', NOW(), NOW()),
(1, 1, '07-对象属性配置', '# 对象属性配置', '属性标志、getter/setter', '教程,JavaScript', '教程/JavaScript/对象属性配置', 'PUBLISHED', NOW(), NOW()),
(1, 1, '08-原型，继承', '# 原型，继承', '原型链、F.prototype、内建原型', '教程,JavaScript', '教程/JavaScript/原型，继承', 'PUBLISHED', NOW(), NOW()),
(1, 1, '09-类', '# 类', 'Class、继承、静态、instanceof、Mixin', '教程,JavaScript', '教程/JavaScript/类', 'PUBLISHED', NOW(), NOW()),
(1, 1, '10-错误处理', '# 错误处理', 'try...catch、自定义 Error', '教程,JavaScript', '教程/JavaScript/错误处理', 'PUBLISHED', NOW(), NOW()),
(1, 1, '11-Promise，async/await', '# Promise，async/await', '回调、Promise 链、微任务、async', '教程,JavaScript', '教程/JavaScript/Promise，async/await', 'PUBLISHED', NOW(), NOW()),
(1, 1, '12-Generator，异步迭代', '# Generator，异步迭代', 'generator、异步迭代', '教程,JavaScript', '教程/JavaScript/Generator，异步迭代', 'PUBLISHED', NOW(), NOW()),
(1, 1, '13-模块', '# 模块', '模块导入导出、动态导入', '教程,JavaScript', '教程/JavaScript/模块', 'PUBLISHED', NOW(), NOW()),
(1, 1, '14-杂项', '# 杂项', 'Proxy、柯里化、Eval、BigInt', '教程,JavaScript', '教程/JavaScript/杂项', 'PUBLISHED', NOW(), NOW()),
(1, 1, '15-文档', '# 文档', 'DOM 树、遍历、搜索、修改、样式、坐标', '教程,JavaScript', '教程/JavaScript/文档', 'PUBLISHED', NOW(), NOW()),
(1, 1, '16-事件', '# 事件', '冒泡捕获、委托、鼠标/键盘/指针事件', '教程,JavaScript', '教程/JavaScript/事件', 'PUBLISHED', NOW(), NOW()),
(1, 1, '17-表单，控件', '# 表单，控件', '表单属性、聚焦、事件', '教程,JavaScript', '教程/JavaScript/表单，控件', 'PUBLISHED', NOW(), NOW()),
(1, 1, '18-页面生命周期', '# 页面生命周期', 'DOMContentLoaded、脚本加载、事件循环', '教程,JavaScript', '教程/JavaScript/页面生命周期', 'PUBLISHED', NOW(), NOW()),
(1, 1, '19-浏览器杂项', '# 浏览器杂项', '弹窗、跨窗口、点击劫持', '教程,JavaScript', '教程/JavaScript/浏览器杂项', 'PUBLISHED', NOW(), NOW()),
(1, 1, '20-二进制数据', '# 二进制数据', 'ArrayBuffer、Blob、File', '教程,JavaScript', '教程/JavaScript/二进制数据', 'PUBLISHED', NOW(), NOW()),
(1, 1, '21-网络请求', '# 网络请求', 'Fetch、WebSocket、XMLHttpRequest', '教程,JavaScript', '教程/JavaScript/网络请求', 'PUBLISHED', NOW(), NOW()),
(1, 1, '22-存储', '# 存储', 'Cookie、LocalStorage、IndexedDB', '教程,JavaScript', '教程/JavaScript/存储', 'PUBLISHED', NOW(), NOW()),
(1, 1, '23-动画', '# 动画', '贝塞尔、JS/CSS 动画', '教程,JavaScript', '教程/JavaScript/动画', 'PUBLISHED', NOW(), NOW()),
(1, 1, '24-Web Components', '# Web Components', 'Custom elements、Shadow DOM、模板', '教程,JavaScript', '教程/JavaScript/Web Components', 'PUBLISHED', NOW(), NOW());

-- ========== 二、叶子文档迁移（节-NN，按学习顺序编号） ==========

-- 01-简介
UPDATE t_kb_personal_doc SET category='教程/JavaScript/简介/节-01' WHERE id=150;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/简介/节-02' WHERE id=151;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/简介/节-03' WHERE id=152;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/简介/节-04' WHERE id=153;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/简介/节-05' WHERE id=154;

-- 02-JavaScript 基础知识
UPDATE t_kb_personal_doc SET category='教程/JavaScript/JavaScript 基础知识/节-01' WHERE id=165;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/JavaScript 基础知识/节-02' WHERE id=166;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/JavaScript 基础知识/节-03' WHERE id=167;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/JavaScript 基础知识/节-04' WHERE id=168;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/JavaScript 基础知识/节-05' WHERE id=169;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/JavaScript 基础知识/节-06' WHERE id=180;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/JavaScript 基础知识/节-07' WHERE id=181;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/JavaScript 基础知识/节-08' WHERE id=182;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/JavaScript 基础知识/节-09' WHERE id=183;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/JavaScript 基础知识/节-10' WHERE id=184;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/JavaScript 基础知识/节-11' WHERE id=195;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/JavaScript 基础知识/节-12' WHERE id=196;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/JavaScript 基础知识/节-13' WHERE id=197;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/JavaScript 基础知识/节-14' WHERE id=198;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/JavaScript 基础知识/节-15' WHERE id=199;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/JavaScript 基础知识/节-16' WHERE id=208;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/JavaScript 基础知识/节-17' WHERE id=211;

-- 03-代码质量
UPDATE t_kb_personal_doc SET category='教程/JavaScript/代码质量/节-01' WHERE id=212;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/代码质量/节-02' WHERE id=213;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/代码质量/节-03' WHERE id=214;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/代码质量/节-04' WHERE id=222;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/代码质量/节-05' WHERE id=226;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/代码质量/节-06' WHERE id=227;

-- 04-对象：基础知识
UPDATE t_kb_personal_doc SET category='教程/JavaScript/对象：基础知识/节-01' WHERE id=228;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/对象：基础知识/节-02' WHERE id=229;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/对象：基础知识/节-03' WHERE id=237;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/对象：基础知识/节-04' WHERE id=238;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/对象：基础知识/节-05' WHERE id=242;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/对象：基础知识/节-06' WHERE id=243;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/对象：基础知识/节-07' WHERE id=244;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/对象：基础知识/节-08' WHERE id=252;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/对象：基础知识/节-09' WHERE id=254;

-- 05-数据类型
UPDATE t_kb_personal_doc SET category='教程/JavaScript/数据类型/节-01' WHERE id=257;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/数据类型/节-02' WHERE id=258;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/数据类型/节-03' WHERE id=259;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/数据类型/节-04' WHERE id=267;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/数据类型/节-05' WHERE id=269;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/数据类型/节-06' WHERE id=272;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/数据类型/节-07' WHERE id=273;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/数据类型/节-08' WHERE id=274;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/数据类型/节-09' WHERE id=283;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/数据类型/节-10' WHERE id=284;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/数据类型/节-11' WHERE id=286;

-- 06-函数进阶内容
UPDATE t_kb_personal_doc SET category='教程/JavaScript/函数进阶内容/节-01' WHERE id=288;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/函数进阶内容/节-02' WHERE id=289;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/函数进阶内容/节-03' WHERE id=298;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/函数进阶内容/节-04' WHERE id=299;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/函数进阶内容/节-05' WHERE id=302;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/函数进阶内容/节-06' WHERE id=303;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/函数进阶内容/节-07' WHERE id=304;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/函数进阶内容/节-08' WHERE id=314;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/函数进阶内容/节-09' WHERE id=316;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/函数进阶内容/节-10' WHERE id=317;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/函数进阶内容/节-11' WHERE id=318;

-- 07-对象属性配置
UPDATE t_kb_personal_doc SET category='教程/JavaScript/对象属性配置/节-01' WHERE id=319;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/对象属性配置/节-02' WHERE id=328;

-- 08-原型，继承
UPDATE t_kb_personal_doc SET category='教程/JavaScript/原型，继承/节-01' WHERE id=331;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/原型，继承/节-02' WHERE id=332;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/原型，继承/节-03' WHERE id=333;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/原型，继承/节-04' WHERE id=334;

-- 09-类
UPDATE t_kb_personal_doc SET category='教程/JavaScript/类/节-01' WHERE id=341;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/类/节-02' WHERE id=346;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/类/节-03' WHERE id=347;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/类/节-04' WHERE id=348;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/类/节-05' WHERE id=349;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/类/节-06' WHERE id=356;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/类/节-07' WHERE id=361;

-- 10-错误处理
UPDATE t_kb_personal_doc SET category='教程/JavaScript/错误处理/节-01' WHERE id=362;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/错误处理/节-02' WHERE id=363;

-- 11-Promise，async/await
UPDATE t_kb_personal_doc SET category='教程/JavaScript/Promise，async/await/节-01' WHERE id=364;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/Promise，async/await/节-02' WHERE id=371;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/Promise，async/await/节-03' WHERE id=376;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/Promise，async/await/节-04' WHERE id=377;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/Promise，async/await/节-05' WHERE id=378;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/Promise，async/await/节-06' WHERE id=379;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/Promise，async/await/节-07' WHERE id=386;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/Promise，async/await/节-08' WHERE id=391;

-- 12-Generator，异步迭代
UPDATE t_kb_personal_doc SET category='教程/JavaScript/Generator，异步迭代/节-01' WHERE id=392;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/Generator，异步迭代/节-02' WHERE id=393;

-- 13-模块
UPDATE t_kb_personal_doc SET category='教程/JavaScript/模块/节-01' WHERE id=394;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/模块/节-02' WHERE id=401;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/模块/节-03' WHERE id=406;

-- 14-杂项
UPDATE t_kb_personal_doc SET category='教程/JavaScript/杂项/节-01' WHERE id=407;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/杂项/节-02' WHERE id=408;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/杂项/节-03' WHERE id=409;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/杂项/节-04' WHERE id=416;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/杂项/节-05' WHERE id=421;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/杂项/节-06' WHERE id=422;

-- 15-文档
UPDATE t_kb_personal_doc SET category='教程/JavaScript/文档/节-01' WHERE id=423;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/文档/节-02' WHERE id=424;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/文档/节-03' WHERE id=431;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/文档/节-04' WHERE id=436;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/文档/节-05' WHERE id=437;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/文档/节-06' WHERE id=438;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/文档/节-07' WHERE id=439;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/文档/节-08' WHERE id=446;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/文档/节-09' WHERE id=451;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/文档/节-10' WHERE id=452;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/文档/节-11' WHERE id=453;

-- 16-事件
UPDATE t_kb_personal_doc SET category='教程/JavaScript/事件/节-01' WHERE id=454;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/事件/节-02' WHERE id=461;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/事件/节-03' WHERE id=464;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/事件/节-04' WHERE id=467;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/事件/节-05' WHERE id=468;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/事件/节-06' WHERE id=469;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/事件/节-07' WHERE id=476;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/事件/节-08' WHERE id=481;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/事件/节-09' WHERE id=482;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/事件/节-10' WHERE id=483;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/事件/节-11' WHERE id=484;

-- 17-表单，控件
UPDATE t_kb_personal_doc SET category='教程/JavaScript/表单，控件/节-01' WHERE id=491;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/表单，控件/节-02' WHERE id=496;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/表单，控件/节-03' WHERE id=497;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/表单，控件/节-04' WHERE id=498;

-- 18-页面生命周期
UPDATE t_kb_personal_doc SET category='教程/JavaScript/页面生命周期/节-01' WHERE id=499;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/页面生命周期/节-02' WHERE id=506;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/页面生命周期/节-03' WHERE id=511;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/页面生命周期/节-04' WHERE id=512;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/页面生命周期/节-05' WHERE id=513;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/页面生命周期/节-06' WHERE id=514;

-- 19-浏览器杂项
UPDATE t_kb_personal_doc SET category='教程/JavaScript/浏览器杂项/节-01' WHERE id=521;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/浏览器杂项/节-02' WHERE id=525;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/浏览器杂项/节-03' WHERE id=527;

-- 20-二进制数据
UPDATE t_kb_personal_doc SET category='教程/JavaScript/二进制数据/节-01' WHERE id=528;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/二进制数据/节-02' WHERE id=529;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/二进制数据/节-03' WHERE id=536;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/二进制数据/节-04' WHERE id=541;

-- 21-网络请求
UPDATE t_kb_personal_doc SET category='教程/JavaScript/网络请求/节-01' WHERE id=542;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/网络请求/节-02' WHERE id=543;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/网络请求/节-03' WHERE id=544;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/网络请求/节-04' WHERE id=551;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/网络请求/节-05' WHERE id=556;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/网络请求/节-06' WHERE id=557;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/网络请求/节-07' WHERE id=558;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/网络请求/节-08' WHERE id=559;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/网络请求/节-09' WHERE id=566;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/网络请求/节-10' WHERE id=571;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/网络请求/节-11' WHERE id=572;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/网络请求/节-12' WHERE id=573;

-- 22-存储
UPDATE t_kb_personal_doc SET category='教程/JavaScript/存储/节-01' WHERE id=574;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/存储/节-02' WHERE id=581;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/存储/节-03' WHERE id=586;

-- 23-动画
UPDATE t_kb_personal_doc SET category='教程/JavaScript/动画/节-01' WHERE id=587;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/动画/节-02' WHERE id=588;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/动画/节-03' WHERE id=589;

-- 24-Web Components
UPDATE t_kb_personal_doc SET category='教程/JavaScript/Web Components/节-01' WHERE id=596;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/Web Components/节-02' WHERE id=601;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/Web Components/节-03' WHERE id=602;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/Web Components/节-04' WHERE id=603;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/Web Components/节-05' WHERE id=604;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/Web Components/节-06' WHERE id=611;
UPDATE t_kb_personal_doc SET category='教程/JavaScript/Web Components/节-07' WHERE id=617;

-- ========== 三、验证 ==========
-- SELECT category, COUNT(*) FROM t_kb_personal_doc WHERE deleted=0 AND category LIKE '教程/JavaScript%' GROUP BY category;
