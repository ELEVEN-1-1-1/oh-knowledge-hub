# -*- coding: utf-8 -*-
"""Generate a UML use-case diagram (SVG) for oh-knowledge-hub backend."""

W, H = 900, 980
BOX_X, BOX_W, BOX_H, BOX_RX = 230, 330, 32, 16
BUS_X = 175
ACTOR_X = 78
RIGHT_X = 800
BOUND_X0, BOUND_X1 = 205, 585
BOUND_Y0, BOUND_Y1 = 64, 958
BAND_X0, BAND_X1 = 214, 576

groups = [
    ("账户与配置", [
        "U1  注册 / 登录",
        "U2  配置模型与人格 prompt",
        "U3  管理个人资料",
    ]),
    ("对话与多模态", [
        "U4  流式对话（RAG 检索增强）",
        "U5  图片理解（视觉描述）",
        "U6  语音识别 / 合成",
        "U7  管理会话历史",
    ]),
    ("知识库", [
        "U8  管理个人知识文档",
        "U9  浏览组织知识库",
        "U10  管理自由区文件",
        "U11  知识整编与评分",
    ]),
    ("图谱 · 检索 · 记忆", [
        "U12  浏览 / 维护知识图谱",
        "U13  管理跨会话记忆",
        "U14  Wikidata 实体增强",
    ]),
    ("健康数据", [
        "U15  查看 / 导入健康数据",
        "U16  生成健康计划卡",
    ]),
    ("系统运维", [
        "U17  记录系统变更",
        "U18  系统健康监测",
    ]),
]

parts = []
add = parts.append

add(f'<svg viewBox="0 0 {W} {H}" xmlns="http://www.w3.org/2000/svg" role="img">')
add('<title>oh-knowledge-hub 后端 UML 用例图</title>')
add('<desc>展示用户、管理员与外部系统对知识中枢后端的用例交互</desc>')

# system boundary
add(f'<rect x="{BOUND_X0}" y="{BOUND_Y0}" width="{BOUND_X1-BOUND_X0}" height="{BOUND_Y1-BOUND_Y0}" '
    f'rx="6" fill="rgba(83,125,150,0.04)" stroke="var(--border)" stroke-width="1"/>')
add(f'<text x="{(BOUND_X0+BOUND_X1)//2}" y="{BOUND_Y0+26}" text-anchor="middle" '
    f'font-family="var(--font-serif)" font-size="14" font-weight="500" fill="var(--text)">'
    f'OH Knowledge Hub 后端系统</text>')

# layout groups
cy = 70
centers = []  # (global index, y)
idx = 0
group_meta = []  # (title, titleBaseline, bandY0, bandY1)
for title, items in groups:
    title_base = cy + 15
    band_y0 = cy
    cy += 26
    row_tops = []
    for _ in items:
        row_tops.append(cy)
        centers.append(cy + BOX_H / 2)
        idx += 1
        cy += 36
    band_y1 = row_tops[-1] + BOX_H + 2
    cy += 14
    group_meta.append((title, title_base, band_y0, band_y1, row_tops))

# draw bands + titles + boxes
for (title, title_base, band_y0, band_y1, row_tops), (_, items) in zip(group_meta, groups):
    add(f'<rect x="{BAND_X0}" y="{band_y0}" width="{BAND_X1-BAND_X0}" height="{band_y1-band_y0}" '
        f'rx="4" fill="rgba(83,125,150,0.05)"/>')
    add(f'<rect x="{BAND_X0+2}" y="{title_base-8}" width="6" height="6" fill="var(--accent)"/>')
    add(f'<text x="{BAND_X0+14}" y="{title_base}" font-family="var(--font-serif)" '
        f'font-size="12" fill="var(--text-light)">{title}</text>')
    for top, label in zip(row_tops, items):
        add(f'<rect x="{BOX_X}" y="{top}" width="{BOX_W}" height="{BOX_H}" rx="{BOX_RX}" '
            f'fill="rgba(83,125,150,0.10)" stroke="var(--accent)" stroke-width="1"/>')
        add(f'<text x="{BOX_X+16}" y="{top+BOX_H/2+4}" font-family="var(--font-serif)" '
            f'font-size="13" fill="var(--text)">{label}</text>')

# bus + associations from primary actor
first_c, last_c = centers[0], centers[-1]
add(f'<line x1="{BUS_X}" y1="{first_c}" x2="{BUS_X}" y2="{last_c}" stroke="#8F867B" stroke-width="1"/>')
for c in centers:
    add(f'<line x1="{BUS_X}" y1="{c}" x2="{BOX_X}" y2="{c}" stroke="#8F867B" stroke-width="1"/>')


def stick(x, y, name, stereo=None, stroke="var(--text)"):
    s = []
    s.append(f'<circle cx="{x}" cy="{y-30}" r="10" fill="none" stroke="{stroke}" stroke-width="1.5"/>')
    s.append(f'<line x1="{x}" y1="{y-20}" x2="{x}" y2="{y+6}" stroke="{stroke}" stroke-width="1.5"/>')
    s.append(f'<line x1="{x-16}" y1="{y-8}" x2="{x+16}" y2="{y-8}" stroke="{stroke}" stroke-width="1.5"/>')
    s.append(f'<line x1="{x}" y1="{y+6}" x2="{x-13}" y2="{y+26}" stroke="{stroke}" stroke-width="1.5"/>')
    s.append(f'<line x1="{x}" y1="{y+6}" x2="{x+13}" y2="{y+26}" stroke="{stroke}" stroke-width="1.5"/>')
    ly = y + 44
    if stereo:
        s.append(f'<text x="{x}" y="{ly}" text-anchor="middle" font-family="var(--font-serif)" '
                 f'font-size="11" fill="var(--text-muted)">&#171;{stereo}&#187;</text>')
        ly += 15
    s.append(f'<text x="{x}" y="{ly}" text-anchor="middle" font-family="var(--font-serif)" '
             f'font-size="13" fill="{stroke}">{name}</text>')
    return "\n".join(s), ly


USER_Y = 500
add(f'<line x1="{ACTOR_X+22}" y1="{USER_Y}" x2="{BUS_X}" y2="{USER_Y}" stroke="#8F867B" stroke-width="1"/>')
fig, _ = stick(ACTOR_X, USER_Y, "用户", stereo="actor")
add(fig)

ADMIN_Y = 650
add(f'<line x1="{ACTOR_X}" y1="{ADMIN_Y-42}" x2="{ACTOR_X}" y2="{USER_Y+40}" stroke="#8F867B" '
    f'stroke-width="1" stroke-dasharray="4 3"/>')
add(f'<path d="M {ACTOR_X} {USER_Y+32} L {ACTOR_X-6} {USER_Y+42} L {ACTOR_X+6} {USER_Y+42} Z" '
    f'fill="var(--bg-card)" stroke="#8F867B" stroke-width="1"/>')
fig, _ = stick(ACTOR_X, ADMIN_Y, "管理员", stereo="actor")
add(fig)

# secondary actors
secondary = [
    ("LLM 服务", ["DeepSeek · Claude", "OpenAI 兼容"], [centers[3], centers[4], centers[10]]),
    ("存储与检索", ["MySQL · Milvus", "Neo4j · MinIO"], [centers[3], centers[7], centers[11]]),
    ("Wikidata", [], [centers[13]]),
    ("华为健康", ["Health Kit / Intervals.icu"], [centers[14]]),
    ("定时调度器", [], [centers[12], centers[15], centers[17]]),
]

# assign y positions with min spacing
ys = []
for name, subs, targets in secondary:
    y = sum(targets) / len(targets)
    if ys and y - ys[-1] < 78:
        y = ys[-1] + 78
    ys.append(y)

for (name, subs, targets), y in zip(secondary, ys):
    for t in targets:
        add(f'<line x1="{BOX_X+BOX_W}" y1="{t}" x2="{RIGHT_X-18}" y2="{y}" '
            f'stroke="#8F867B" stroke-width="1"/>')
    fig, ly = stick(RIGHT_X, y, name, stereo="系统")
    add(fig)
    for i, sub in enumerate(subs):
        add(f'<text x="{RIGHT_X}" y="{ly+14+i*14}" text-anchor="middle" font-family="var(--font-serif)" '
            f'font-size="11" fill="var(--text-muted)">{sub}</text>')

add('</svg>')

svg = "\n".join(parts)
with open("docs/backend-usecase.svg", "w", encoding="utf-8") as f:
    f.write(svg)
print(svg)
