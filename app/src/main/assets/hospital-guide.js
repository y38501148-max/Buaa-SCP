// 仅重排校医院「就医指南」的目录和文章。找不到正文时保留官网页面。
(() => {
  if (location.origin !== 'https://xyy.buaa.edu.cn' || document.getElementById('mobile-guide')) return
  const directory = /^\/fwzn\/jyzn(?:\/\d+)?\.htm$/.test(location.pathname)
  const article = /^\/info\/1099\/\d+\.htm$/.test(location.pathname)
  const list = document.querySelector('.main_conRCb ul')
  const content = document.querySelector('.main_conDiv .v_news_content')
  const heading = document.querySelector('.main_contit h2')
  if (!(directory && list?.querySelector('a[href*="/1099/"]')) && !(article && content && heading)) return

  function element(tag, text, className) {
    const node = document.createElement(tag)
    if (text) node.textContent = text
    if (className) node.className = className
    return node
  }

  const page = element('main')
  page.id = 'mobile-guide'
  const source = element('header')
  source.append(element('span', '北京航空航天大学校医院'))
  const link = element('a', directory ? '医院官网 ↗' : '指南目录')
  link.href = directory ? '/' : '/fwzn/jyzn.htm'
  source.append(link)
  page.append(source)

  if (directory) {
    const search = element('input')
    search.type = 'search'
    search.placeholder = '搜索就医指南'
    search.setAttribute('aria-label', search.placeholder)
    const empty = element('p', '没有找到匹配的指南，请换个关键词。', 'empty')
    empty.hidden = true
    const items = Array.from(list.querySelectorAll('li'))
    search.addEventListener('input', () => {
      const query = search.value.trim().toLowerCase()
      for (const row of items) row.hidden = !row.textContent.toLowerCase().includes(query)
      empty.hidden = items.some(row => !row.hidden)
    })
    list.className = 'directory'
    page.append(search, list, empty)
    const pager = document.querySelector('.p_pages, .pb_sys_common')
    if (pager?.querySelector('a[href]')) page.append(pager)
  } else {
    const published = document.querySelector('.main_contit p')?.textContent.match(/\d{4}-\d{2}-\d{2}/)
    page.append(element('h1', heading.textContent.trim(), 'title'))
    if (published) page.append(element('time', published[0]))
    content.querySelectorAll('style,script').forEach(node => node.remove())
    content.querySelectorAll('[style],[width],[height]').forEach(node => {
      node.removeAttribute('width')
      node.removeAttribute('height')
      for (const prop of Array.from(node.style)) {
        if (!['font-weight', 'font-style', 'text-decoration', 'vertical-align'].includes(prop)) {
          node.style.removeProperty(prop)
        }
      }
    })
    content.querySelectorAll('p').forEach(p => {
      const text = p.textContent.trim()
      if (!text && !p.querySelector('img,video,iframe')) p.remove()
      if (/^[一二三四五六七八九十]+、/.test(text) && text.length < 36) p.classList.add('section')
    })
    content.querySelectorAll('table').forEach(table => {
      const container = element('div', null, 'table-scroll')
      container.tabIndex = 0
      container.setAttribute('aria-label', '可横向滑动查看表格')
      table.before(container)
      container.append(table)
    })
    page.append(content)
    const next = document.querySelector('.main_art')
    if (next) page.append(next)
  }

  const meta = document.querySelector('meta[name="viewport"]') || element('meta')
  meta.name = 'viewport'
  meta.content = 'width=device-width,initial-scale=1'
  document.head.append(meta)
  Array.from(document.styleSheets).forEach(sheet => { sheet.disabled = true })
  document.documentElement.removeAttribute('style')
  document.body.removeAttribute('style')
  document.body.replaceChildren(page)
  document.head.append(element('style', `
    * { box-sizing:border-box }
    body { margin:0; color:#16243b; background:#f4f6fa; font:16px/1.7 sans-serif; overflow-wrap:anywhere }
    main { max-width:720px; margin:auto; padding:18px 16px 32px }
    a { color:#086b60; text-underline-offset:3px }
    header { display:flex; justify-content:space-between; align-items:center; gap:8px; font-size:13px; color:#596779 }
    header a { font-weight:600; text-decoration:none; padding:10px 0; white-space:nowrap }
    input { display:block; width:100%; font:inherit; background:white; margin:8px 0 16px;
      padding:12px 16px; color:inherit; border:1px solid #c8d5e1; border-radius:14px }
    input:focus, a:focus-visible { outline:2px solid #138377 }
    ul { margin:0; padding:0; list-style:none }
    .directory { padding:0 16px; border-radius:18px; background:white }
    .directory li + li { border-top:1px solid #e6eaf2 }
    .directory a { position:relative; display:flex; flex-direction:column-reverse; gap:4px;
      padding:14px 24px 14px 0; color:inherit; text-decoration:none }
    .directory a::after { content:''; position:absolute; top:calc(50% - 5px); right:4px;
      width:8px; height:8px; border:solid #758aa3; border-width:2px 2px 0 0; transform:rotate(45deg) }
    .directory em { font:600 16px/1.5 sans-serif }
    .directory span, time { font-size:13px; color:#627084 }
    .empty { text-align:center; color:#526274 }
    body:has(.title) { background:#fff }
    h1.title { margin:12px 0 4px; font-size:23px; line-height:1.45; color:#0b1b36 }
    .v_news_content { margin:18px 0; border-top:1px solid #e6eaf2; font-size:17px; line-height:1.85 }
    .v_news_content :is(h1,h2,h3,.section) { color:#086b60; font-size:19px; margin:22px 0 10px; font-weight:bold }
    p { margin:12px 0 }
    img { display:block; max-width:100%; height:auto; margin:12px auto }
    .table-scroll { overflow-x:auto; margin:16px 0; border:1px solid #cfdfdf; border-radius:12px }
    table { width:100%; border-collapse:collapse; font-size:14px; line-height:1.6 }
    tr:first-child { background:#e3f5f0; color:#086b60; font-weight:bold }
    td, th { padding:8px; min-width:7em; vertical-align:middle; border:1px solid #dbe4ec }
    td p, th p { margin:0 }
    .main_art li { padding:12px 0; border-top:1px solid #e6eaf2; font-size:15px }
  `))
})()
