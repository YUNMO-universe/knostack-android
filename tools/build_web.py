# -*- coding: utf-8 -*-
"""把桌面演示原型改造成 App 内嵌页面：去掉演示外壳，保留视觉与九屏结构。"""
import re, os, shutil, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = "/workspace/知栈-交互原型.html"
OUT = os.path.join(ROOT, "app/src/main/assets/www/index.html")
TOOLS = os.path.join(ROOT, "tools")

# 仓库未携带桌面原型时，直接使用 app/src/main/assets/www 中已提交的页面，
# 只同步 tools/app.js，避免构建脚本在干净克隆上直接失败。
if not os.path.exists(SRC):
    print("build_web: prototype not found at %s; keeping existing assets/www" % SRC)
    shutil.copyfile(os.path.join(TOOLS, "app.js"), os.path.join(os.path.dirname(OUT), "app.js"))
    sys.exit(0)

html = open(SRC, encoding="utf-8").read()

def must_replace(s, old, new, count=1, label=""):
    if old not in s:
        raise SystemExit("MISSING[%s]: %s" % (label, old[:80]))
    return s.replace(old, new, count)

css = re.search(r"<style>(.*?)</style>", html, re.S).group(1)

sprite = re.search(r"(<svg width=\"0\" height=\"0\"[^>]*>.*?</svg>)", html, re.S).group(1)
sprite = sprite.replace("</defs>", '<symbol id="i-compass" viewBox="0 0 24 24"><circle cx="12" cy="12" r="9"/><path d="m15.5 8.5-2.2 5.3-5.3 2.2 2.2-5.3 5.3-2.2Z"/></symbol><symbol id="i-flag" viewBox="0 0 24 24"><path d="M5 21V4"/><path d="M5 5h11l-2 3.5L16 12H5"/></symbol><symbol id="i-target" viewBox="0 0 24 24"><circle cx="12" cy="12" r="8.5"/><circle cx="12" cy="12" r="4.5"/><circle cx="12" cy="12" r="1" fill="currentColor" stroke="none"/></symbol></defs>', 1)
inner = re.search(r"<div class=\"phone-screen\" id=\"phone\" data-theme=\"light\">(.*?)</div><!-- /phone-screen -->", html, re.S).group(1)

# 1. 去掉模拟状态栏（真机使用系统状态栏）
inner = re.sub(r"\s*<!-- status bar -->.*?</div>\s*(?=<div class=\"app\")", "\n          ", inner, count=1, flags=re.S)
assert 'class="statusbar"' not in inner

# 2. 今日页动态锚点
inner = must_replace(inner, '<div class="eyebrow">12月14日 · 周日</div>', '<div class="eyebrow" id="todayDate">12月14日 · 周日</div>', label="todayDate")
inner = must_replace(inner, '<h1 class="h1">晚上好，林溪</h1>', '<h1 class="h1" id="todayGreeting">晚上好，林溪</h1>', label="greeting")
inner = must_replace(inner,
    '<span class="streak-pill"><svg class="ico"><use href="#i-flame"/></svg>连续 12 天</span>',
    '<span class="streak-pill"><svg class="ico"><use href="#i-flame"/></svg><span id="streakText">连续 12 天</span></span>', label="streak")
inner = must_replace(inner, '<span class="hero-tag">今日路径 · 约 22 分钟</span>', '<span class="hero-tag" id="heroTag">今日路径 · 约 22 分钟</span>', label="heroTag")
inner = must_replace(inner, '<span class="hero-step">1 / 3</span>', '<span class="hero-step" id="heroStep">0 / 3</span>', label="heroStep")
inner = must_replace(inner, '<div class="hero-progress"><i></i></div>', '<div class="hero-progress"><i id="heroBar" style="width:0%"></i></div>', label="heroBar")
inner = must_replace(inner, '<button class="hero-link" data-toast="今日计划：22 分钟 · 3 件事（原型）">调整计划</button>', '<button class="hero-link" data-open="plan">调整计划</button>', label="plan")
inner = must_replace(inner, '<div class="section-head"><h3>今日 3 件事</h3><span>已完成 1 / 3</span></div>', '<div class="section-head"><h3>今日 3 件事</h3><span id="doneCount">已完成 0 / 3</span></div>', label="doneCount")

# 三件事改为动态渲染
start = inner.index('<button class="task done" data-go="review">')
end = inner.index('<div class="coach-card">')
inner = inner[:start] + '<div id="taskList"></div>\n\n                ' + inner[end:]
inner = must_replace(inner, '<b>82</b><span>较上周 +7 · 3 个薄弱点</span>', '<b id="mockBest">82</b><span id="mockDelta">较上周 +7 · 3 个薄弱点</span>', label="mockBanner")

# 2.6 今日页平板双栏：任务列在左，教练卡与模考在右
i1 = inner.index('<div class="section-head"><h3>今日 3 件事</h3>')
inner = inner[:i1] + '<div class="today-grid"><div class="today-main">' + inner[i1:]
i2 = inner.index('<div id="taskList"></div>') + len('<div id="taskList"></div>')
inner = inner[:i2] + '</div><div class="today-side">' + inner[i2:]
i3 = inner.index('<button class="mock-banner" data-go="mock">')
i4 = inner.index('</button>', i3) + len('</button>')
inner = inner[:i4] + '</div></div>' + inner[i4:]

# 2.5 学习起始页（默认入口）与导航
inner = must_replace(inner, '<section class="screen active" data-screen="today">', '<section class="screen" data-screen="today">', label="todayInactive")
start_screen = '''<section class="screen active" data-screen="start">
              <div class="scroll">
                <div class="topbar">
                  <div><div class="eyebrow">Start Here</div><h1 class="h1" id="startTitle">今天想学点什么？</h1></div>
                  <button class="icon-btn" data-open="kb" aria-label="知识库"><svg class="ico"><use href="#i-layers"/></svg></button>
                </div>
                <p class="start-lead" id="startLead">选一个主题，用 3 个问题明确目标、现有理解与范围，自动生成一条可探索的学习脉络；每学完一步，知识库就长一点。</p>
                <div id="startBody"></div>
              </div>
            </section>

            '''
inner = must_replace(inner, '<div class="app" id="app">\n', '<div class="app" id="app">\n            ' + start_screen, label="startScreen")
inner = must_replace(inner,
    '<button class="tab active" data-tab="today"><span class="tab-ico"><svg class="ico"><use href="#i-home"/></svg></span><span>今日</span></button>',
    '<button class="tab active" data-tab="start"><span class="tab-ico"><svg class="ico"><use href="#i-compass"/></svg></span><span>起点</span></button>\n            <button class="tab" data-tab="today"><span class="tab-ico"><svg class="ico"><use href="#i-home"/></svg></span><span>今日</span></button>',
    label="tabStart")

# 3. 资料页整体动态化
lib_new = '''<section class="screen" data-screen="library">
              <div class="scroll">
                <div class="topbar">
                  <div><div class="eyebrow">Library</div><h1 class="h1">资料库</h1></div>
                  <button class="icon-btn primary" data-open="import" aria-label="添加资料"><svg class="ico"><use href="#i-plus"/></svg></button>
                </div>
                <div class="channel-grid" aria-label="资料库三路来源">
                  <button class="channel-card upload" data-import-file>
                    <span class="ch-ico"><svg class="ico"><use href="#i-file"/></svg></span>
                    <b>本地上传</b><small>PDF · EPUB · MD</small>
                  </button>
                  <button class="channel-card web" data-open="web">
                    <span class="ch-ico"><svg class="ico"><use href="#i-search"/></svg></span>
                    <b>网络检索</b><small>搜索网页抓正文</small>
                  </button>
                  <button class="channel-card ai" data-open="ai">
                    <span class="ch-ico"><svg class="ico"><use href="#i-spark"/></svg></span>
                    <b>AI 生成</b><small>DeepSeek Flash</small>
                  </button>
                </div>
                <button class="search" id="searchBtn" data-open="search" aria-label="搜索资料">
                  <svg class="ico"><use href="#i-search"/></svg><span>搜索资料、概念或卡片</span><em>本地</em>
                </button>
                <div class="seg lib-seg">
                  <button class="active">列表</button>
                  <button data-go="map"><svg class="ico"><use href="#i-map"/></svg>知识图谱</button>
                </div>
                <div class="chips" id="libChips"></div>
                <div id="digestSlot"></div>
                <div id="sourceList"></div>
                <p class="empty-tip" id="libEmpty" hidden>这个来源下还没有资料。用上方「本地上传 / 网络检索 / AI 生成」添加一份。</p>
              </div>
            </section>'''
inner = re.sub(r'<section class="screen" data-screen="library">.*?</section>', lib_new, inner, count=1, flags=re.S)

# 4. 图谱统计锚点
inner = must_replace(inner, '<div class="stat-chip"><b>65%</b><span>平均掌握</span></div>', '<div class="stat-chip"><b id="mapAvg">65%</b><span>平均掌握</span></div>', label="mapAvg")
inner = must_replace(inner, '<div class="stat-chip"><b>3 个</b><span>薄弱概念</span></div>', '<div class="stat-chip"><b id="mapWeak">3 个</b><span>薄弱概念</span></div>', label="mapWeak")
inner = must_replace(inner, '<div class="stat-chip"><b>5 张</b><span>今日可补弱卡</span></div>', '<div class="stat-chip"><b id="mapCards">5 张</b><span>薄弱关联卡</span></div>', label="mapCards")

# 5. 课堂
inner = must_replace(inner, 'data-toast="打开讲义 p.67 §3.2（原型）"', 'data-cite="贝叶斯公式的直觉 · 讲义 p.67"', label="cite67")
inner = must_replace(inner, 'data-toast="打开讲义 p.66（原型）"', 'data-cite="条件概率的定义 · 讲义 p.66"', label="cite66")
inner = inner.replace('data-toast="按住说话（原型演示语音入口）"', 'data-voice')
inner = must_replace(inner, '<span class="pill pill-green">费曼模式待解锁</span>', '<span class="pill pill-green" id="feynmanPill">费曼模式待解锁</span>', label="feynman")

# 6. 复习
inner = must_replace(inner, '<svg class="ico"><use href="#i-spark"/></svg>今日 +20 XP</span>', '<svg class="ico"><use href="#i-spark"/></svg><span id="revXP">今日 +0 XP</span></span>', label="revXP")
inner = must_replace(inner, '<button data-toast="错题本：3 道高频错题（原型）">错题本 3</button>', '<button data-open="mistakes">错题本 <span id="mistakeCount">0</span></button>', label="mistakes")
inner = must_replace(inner, '<span class="rt-total">今日共 18 张</span>', '<span class="rt-total" id="revTotal">今日共 18 张</span>', label="revTotal")

# 7. 模考报告
inner = must_replace(inner, '<button class="back-btn" data-toast="已导出 PDF 到「下载」" aria-label="导出">', '<button class="back-btn" data-open="export" aria-label="导出">', label="mockExport")
inner = must_replace(inner, '<div class="score-inner"><b>82</b><span>分</span></div>', '<div class="score-inner"><b id="mockScore">82</b><span>分</span></div>', label="mockScore")
inner = must_replace(inner, '<span class="pill pill-green">良好 · 较上次 +7</span>', '<span class="pill pill-green" id="mockPill">良好 · 较上次 +7</span>', label="mockPill")
inner = must_replace(inner, '<h2>基础稳了，<br>贝叶斯还在漏。</h2>', '<h2 id="mockTitle">基础稳了，<br>贝叶斯还在漏。</h2>', label="mockTitle")
inner = must_replace(inner, '<div class="mstat"><b>21 / 25</b><span>答对题数</span></div>', '<div class="mstat"><b id="mockAcc">21 / 25</b><span>答对题数</span></div>', label="mockAcc")
inner = must_replace(inner, '<div class="mstat"><b>1.5 分/题</b><span>平均用时</span></div>', '<div class="mstat"><b id="mockPace">1.5 分/题</b><span>平均用时</span></div>', label="mockPace")
inner = must_replace(inner, '<div class="mstat"><b>3 个</b><span>薄弱概念</span></div>', '<div class="mstat"><b id="mockWeak">3 个</b><span>薄弱概念</span></div>', label="mockWeak")

# 8. 我的
inner = must_replace(inner, '<div class="eyebrow">Me &amp; Privacy</div>', '<div class="eyebrow">Me &amp; API</div>', label="meEyebrow")
inner = must_replace(inner, '<button class="icon-btn" data-toast="设置（原型）" aria-label="设置">', '<button class="icon-btn" data-open="settings" aria-label="设置">', label="settingsBtn")
inner = must_replace(inner, '<span class="pill pill-amber"><svg class="ico"><use href="#i-flame"/></svg>12 天</span>', '<span class="pill pill-amber"><svg class="ico"><use href="#i-flame"/></svg><span id="profileStreakText">12 天</span></span>', label="profileStreak")
inner = must_replace(inner, '<div class="pstat"><b>12</b><span>连续学习</span></div>', '<div class="pstat"><b id="pStreak">12</b><span>连续学习</span></div>', label="pStreak")
inner = must_replace(inner, '<div class="pstat"><b>46</b><span>已掌握概念</span></div>', '<div class="pstat"><b id="pMastered">3</b><span>已掌握概念</span></div>', label="pMastered")
inner = must_replace(inner, '<div class="pstat"><b>82</b><span>模考最佳</span></div>', '<div class="pstat"><b id="pBest">82</b><span>模考最佳</span></div>', label="pBest")
inner = must_replace(inner, '<span>4 次 <svg class="ico"><use href="#i-chevron-right"/></svg></span>', '<span><span id="auditCount">0 次</span> <svg class="ico"><use href="#i-chevron-right"/></svg></span>', label="auditCount")
inner = must_replace(inner, 'data-toast="学习教练：每日 20:30 提醒 · 每天最多 2 次（原型）"', 'data-open="reminder"', label="reminderRow")
inner = must_replace(inner, '<span class="row-main"><b>学习教练与节奏</b><small>每日 20:30 提醒 · 最多 2 次 · 可开免打扰</small></span>', '<span class="row-main"><b>学习教练与节奏</b><small id="reminderSub">每日 20:30 提醒 · 仅本机通知</small></span>', label="reminderSub")
inner = must_replace(inner, 'data-toast="导出：Markdown / PDF / PPTX / Anki 包（原型）"', 'data-open="export"', label="exportRow")
inner = must_replace(inner, '<span class="row-main"><b>导出与备份</b><small>Markdown、PDF、PPTX、Anki 包；数据随时可带走</small></span>', '<span class="row-main"><b>导出与备份</b><small>学习报告、数据备份、学习配方与恢复</small></span>', label="exportSub")
inner = must_replace(inner, '知栈 KnoStack · v1.0 设计原型 · 本地优先', '知栈 KnoStack · v1.6.0 · 起始页 · 学习脉络 · 知识库', label="version")
inner = must_replace(inner, '<div class="privacy-head">', '<div class="privacy-head">', label="noop")
inner = must_replace(inner, '<b>你自己的 API</b>', '<b id="routeCloud">DeepSeek Flash</b>', label="routeCloud")
inner = must_replace(inner, 'API Key 存入 Android Keystore；数据库可选 SQLCipher 加密；备份默认排除学习资料。', 'API Key 存入 Android Keystore；支持 DeepSeek、OpenAI 与自定义兼容接口；备份默认排除学习资料。', label="privacyFoot")
inner = must_replace(inner, '你的资料只保存在这台手机；通知、云 API 与模型下载都可以稍后再开。', '你的资料只保存在这台手机；需要更强回答时，可自行接入 DeepSeek Flash 等外部 API。', label="obPrivacy")

# 9. 首启
inner = must_replace(inner, '<b>知栈 KnoStack</b><small>ANDROID</small>', '<b>知栈 KnoStack</b><small>ANDROID · v1.6.0</small>', label="obBrand")
ob_a = inner.index('<button class="btn ob-primary"')
ob_b = inner.index('</div>\n            </section>\n\n          </div><!-- /app -->', ob_a)
ob_btns = '''<button class="btn ob-primary" id="obStart">开始规划我的学习 <svg class="ico"><use href="#i-arrow-right"/></svg></button>
                <button class="btn ob-ghost" id="obImport">先导入一份资料</button>
                <div class="ob-alt"><button class="link-btn" id="obDemo">或先体验一节示例课</button></div>
              '''
inner = inner[:ob_a] + ob_btns + inner[ob_b:]

# 10. 导入弹层选项
inner = must_replace(inner, 'data-toast="已打开系统文件选择器（原型）"', 'data-import-file', label="importFile")
inner = must_replace(inner, '<small>PDF、EPUB、Markdown、图片（OCR）</small>', '<small>PDF、EPUB、Markdown、TXT、HTML · 本机解析</small>', label="importFileSub")
inner = must_replace(inner, 'data-toast="粘贴网页链接，只抓正文（原型）"', 'data-open="link"', label="importLink")
inner = must_replace(inner, 'data-toast="知栈已出现在系统分享面板（原型）"', 'data-open="sharein"', label="importShare")

# 11. 白盒
inner = must_replace(inner, '<small>模型</small><b>本地 · Qwen3-4B</b>', '<small>模型</small><b id="traceModel">未配置 API Key</b>', label="traceModel")
inner = must_replace(inner, '<small>上下文</small><b>3 个片段 · 1,840 tokens</b>', '<small>上下文</small><b id="traceCtx">3 个片段 · 1,840 tokens</b>', label="traceCtx")
inner = must_replace(inner, '<small>工具</small><b>白板绘制 · 未联网</b>', '<small>工具</small><b id="traceTools">未配置 API Key · 显示内置示例</b>', label="traceTools")

# 12. 云端记录
inner = re.sub(r'<div class="log-list">.*?</div>\s*<div class="trace-guard"', '<div class="log-list" id="logList"></div>\n              <div class="trace-guard"', inner, count=1, flags=re.S)
inner = must_replace(inner, 'data-toast="已清空云端调用记录（原型）"', 'id="clearLogs"', label="clearLogs")

# 13. Agent 工坊导出
inner = must_replace(inner, '<button class="btn btn-soft" data-toast="已导出学习配方 .json（原型）">导出学习配方</button>', '<button class="btn btn-soft" data-export="recipe">导出学习配方</button>', label="recipe")

# 13b. Agent 工坊：静态列表改为动态 API 配置面板
agent_rows_start = inner.index('<div style="margin:2px 0 8px">')
agent_rows_end = inner.index('<div class="sheet-btns">', agent_rows_start)
agent_panel = '''<div id="agentBanner"></div>
              <div class="agent-detail" id="agentDetail"></div>
              <div class="agent-list" id="agentList"></div>
              '''
inner = inner[:agent_rows_start] + agent_panel + inner[agent_rows_end:]
inner = must_replace(inner, '<div><div class="eyebrow">Agent Workshop</div><h2>Agent 工坊</h2><p>每个智能体的提示词、模型、工具与预算都可以查看和改。</p></div>',
                     '<div><div class="eyebrow">Agent Workshop</div><h2>Agent 工坊</h2><p>9 个 Agent 全部通过外部 API 运行，不使用本地模型；点一个改提示词、模型与预算，或直接试运行。</p></div>', label="agentHead")
inner = must_replace(inner, '<span class="row-main"><b>Agent 工坊</b><small>8 个智能体 · 可查看提示词、工具、花费与运行轨迹</small></span>',
                     '<span class="row-main"><b>Agent 工坊</b><small>9 个 Agent · 全部通过外部 API 运行 · 可改提示词、模型与预算</small></span>', label="agentRow")
inner = must_replace(inner, '<b>全概率公式：把一整块切成几刀</b>', '<b id="visTitle">全概率公式：把一整块切成几刀</b>', label="visTitle")
inner = must_replace(inner, '<button class="pill pill-outline" data-open="trace"><svg class="ico"><use href="#i-activity"/></svg>白盒</button>',
                     '<div class="class-top-actions">\n                    <button class="pill pill-outline" id="clearChat" aria-label="清空对话记录"><svg class="ico"><use href="#i-x"/></svg>清空对话</button>\n                    <button class="pill pill-outline" data-open="trace"><svg class="ico"><use href="#i-activity"/></svg>白盒</button>\n                  </div>', label="classActions")

# 14. 「我的」页：隐私卡改为外部 API 卡（降低隐私门槛，突出 DeepSeek Flash）
me_start = inner.index('<div class="sec-label">隐私与模型')
me_end = inner.index('<div class="sec-label">工具与扩展</div>')
api_card = """<div class="sec-label">外部 API 与模型 <span>DeepSeek Flash</span></div>
                <div class="privacy-card" id="apiCard">
                  <div class="privacy-head">
                    <span class="shield-orb"><svg class="ico"><use href="#i-shield"/></svg></span>
                    <div>
                      <b id="apiCardTitle">外部模型：DeepSeek Flash</b>
                      <span id="privacySub">尚未配置 API Key · Agent 工坊的 9 个 Agent 需要 API</span>
                    </div>
                  </div>
                  <div class="routing" id="routing">
                    <div class="route-node">
                      <small>本机引擎</small>
                      <b>诊断 · 复习 · 图谱</b>
                      <span>离线可用</span>
                    </div>
                    <span class="route-link"><svg class="ico"><use href="#i-arrow-right"/></svg></span>
                    <div class="route-node route-cloud">
                      <small>外部 API · Agent 运行</small>
                      <b id="routeCloud">DeepSeek Flash</b>
                      <span>规划 · 课堂 · Agent</span>
                    </div>
                  </div>
                  <button class="audit-btn" data-open="settings">
                    配置模型与 API Key
                    <span><svg class="ico"><use href="#i-chevron-right"/></svg></span>
                  </button>
                  <button class="audit-btn" data-open="cloudlog" style="margin-top:6px">
                    查看 API 调用记录
                    <span><span id="auditCount">0 次</span> <svg class="ico"><use href="#i-chevron-right"/></svg></span>
                  </button>
                  <div class="privacy-foot">
                    <svg class="ico"><use href="#i-lock"/></svg>
                    <span>API Key 仅保存在本机，可随时在设置中清除；课堂提问与 AI 生成内容会发送到所选外部 API。</span>
                  </div>
                </div>

                """
inner = inner[:me_start] + api_card + inner[me_end:]

# 15. 首启：三路资料 + 外部 API 叙事
ob_feats = [
    ('<div class="ob-feat"><span class="ob-num">01</span><div><b>收 → 诊 → 学 → 练 → 复</b><span>一份 PDF 丢进来，自动变成诊断、课堂、卡片和今日路径。</span></div></div>',
     '<div class="ob-feat"><span class="ob-num">01</span><div><b>学习起始页：先探索，再生成脉络</b><span>说出想学的主题，3 个问题校准目标与范围，自动生成可延伸的学习路径。</span></div></div>'),
    ('<div class="ob-feat"><span class="ob-num">02</span><div><b>本地优先，不上传也能学</b><span>端侧模型处理日常任务；要用云端时，先脱敏、先给你看。</span></div></div>',
     '<div class="ob-feat"><span class="ob-num">02</span><div><b>边学边长大的知识库</b><span>每完成一步，命题、复述、易错点自动沉淀；三路资料汇入同一个资料库。</span></div></div>'),
    ('<div class="ob-feat"><span class="ob-num">03</span><div><b>白盒 Agent，而不是黑箱</b><span>每个回答用了什么片段、什么模型、花了多少，都能展开看。</span></div></div>',
     '<div class="ob-feat"><span class="ob-num">03</span><div><b>Agent 全部走外部 API，默认 DeepSeek Flash</b><span>9 个 Agent（规划、课堂、点评、视觉讲解）通过兼容接口运行；未配置时仅显示内置示例。</span></div></div>')
]
for old_f, new_f in ob_feats:
    inner = must_replace(inner, old_f, new_f, label="obFeat")
ob_p_start = inner.index('<div class="ob-privacy">')
ob_p_end = inner.index('<button class="btn ob-primary"', ob_p_start)
ob_p = """<div class="ob-privacy">
                  <svg class="ico"><use href="#i-spark"/></svg>
                  <div><b>免登录 · 填入 API Key 即用</b><span>不配置也能用诊断、复习与图谱；接入 DeepSeek Flash 后，Agent 工坊与脉络规划全部通过 API 运行。</span></div>
                </div>
                """
inner = inner[:ob_p_start] + ob_p + inner[ob_p_end:]

# 16. 添加资料弹层：三大来源
imp_start = inner.index('<div class="sheet" id="sheet-import">')
imp_end = inner.index('<!-- ===== sheet: trace ===== -->')
import_sheet = """<div class="sheet" id="sheet-import">
            <div class="sheet-scrim" data-close></div>
            <div class="sheet-panel">
              <div class="grabber"></div>
              <div class="sheet-head">
                <div><div class="eyebrow">Add Material</div><h2>添加资料</h2><p>资料库由网络检索、本地上传与 AI 生成三部分组成。选一种方式开始。</p></div>
                <button class="sheet-close" data-close aria-label="关闭"><svg class="ico"><use href="#i-x"/></svg></button>
              </div>
              <div class="import-list">
                <button class="import-opt" data-import-file>
                  <span class="import-ico"><svg class="ico"><use href="#i-file"/></svg></span>
                  <div><b>本地上传</b><small>PDF、EPUB、Markdown、TXT、HTML · 本机解析</small></div>
                  <svg class="ico"><use href="#i-chevron-right"/></svg>
                </button>
                <button class="import-opt" data-open="web">
                  <span class="import-ico"><svg class="ico"><use href="#i-search"/></svg></span>
                  <div><b>网络检索</b><small>搜索公开网页，抓取正文并收入资料库</small></div>
                  <svg class="ico"><use href="#i-chevron-right"/></svg>
                </button>
                <button class="import-opt" data-open="ai">
                  <span class="import-ico"><svg class="ico"><use href="#i-spark"/></svg></span>
                  <div><b>AI 生成</b><small>用 DeepSeek Flash 按主题生成讲义、例题或对比</small></div>
                  <svg class="ico"><use href="#i-chevron-right"/></svg>
                </button>
                <button class="import-opt" data-open="sharein">
                  <span class="import-ico"><svg class="ico"><use href="#i-share"/></svg></span>
                  <div><b>从其他 App 分享进来</b><small>浏览器、网盘、微信读书、文件管理器都可以</small></div>
                  <svg class="ico"><use href="#i-chevron-right"/></svg>
                </button>
                <button class="import-opt sample" data-import-sample>
                  <span class="import-ico"><svg class="ico"><use href="#i-spark"/></svg></span>
                  <div><b>导入示例：贝叶斯思维 · 第 2 章</b><small>1 分钟看完「消化 → 诊断 → 课堂 → 卡片」</small></div>
                  <svg class="ico"><use href="#i-chevron-right"/></svg>
                </button>
              </div>
              <div class="sheet-foot"><svg class="ico"><use href="#i-lock"/></svg><span>网络检索会抓取公开网页正文；AI 生成会把主题发送到已配置的外部 API。</span></div>
            </div>
          </div>

          """
inner = inner[:imp_start] + import_sheet + inner[imp_end:]

# 17. 调用记录弹层：去掉隐私拦截叙事
inner = must_replace(inner, '<div><div class="eyebrow">Cloud Audit</div><h2>云端调用记录</h2><p>每一次离开手机的内容，都留痕、可查、可删。</p></div>',
                     '<div><div class="eyebrow">API Calls</div><h2>API 调用记录</h2><p>课堂提问、连通性测试与 AI 生成的外部模型调用摘要。</p></div>', label="cloudlogHead")
inner = must_replace(inner, '<span>开启「仅本地模式」后，以上类型的请求会被直接拦截；本地模型仍可完成卡片、问答与短讲解。</span>',
                     '<span>仅保留最近 50 条调用摘要，不保存 API Key。清空记录不会影响资料、卡片与学习进度。</span>', label="cloudlogGuard")

SHEETS = open(os.path.join(TOOLS, "extra_sheets.html"), encoding="utf-8").read()
inner = must_replace(inner, '<div class="toast" id="toast"', SHEETS + '\n          <div class="toast" id="toast"', label="toast")

EXTRA_CSS = open(os.path.join(TOOLS, "app_extra.css"), encoding="utf-8").read()

out = '''<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no, viewport-fit=cover">
<meta name="theme-color" content="#F5F1E8">
<title>知栈 KnoStack</title>
<style>
''' + css + '''
</style>
<style id="app-extra">
''' + EXTRA_CSS + '''
</style>
</head>
<body class="app-body">
''' + sprite + '''
<div class="phone-screen" id="phone" data-theme="light">
''' + inner + '''
</div>
<script src="app.js"></script>
</body>
</html>
'''
open(OUT, "w", encoding="utf-8").write(out)
shutil.copyfile(os.path.join(TOOLS, "app.js"), os.path.join(os.path.dirname(OUT), "app.js"))
print("built", OUT, len(out), "chars")
