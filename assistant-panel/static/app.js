/* پنل دانش — رابط بدون build. همه متن‌ها با textContent درج می‌شوند. */

const state = {
  conversations: [],
  conversationId: null,
  contentId: null,
  library: false,
  content: null,
  notes: [],
  versions: [],
  viewVersion: null,
  mode: "both",
  showGlossary: true,
  showAnalysis: true,
  pollTimer: null,
  searchTerm: "",
  matches: [],
  matchIndex: -1,
};

const KIND_FA = {
  article: "مقاله",
  translation: "ترجمه",
  gallery: "گالری",
  book: "پژوهش کتاب",
  comparison: "مقایسه",
  research: "تحقیق",
};

const STATUS_FA = {
  complete: "کامل",
  generating: "در حال تولید",
  draft: "پیش‌نویس",
  error: "خطا",
};

const READ_FA = {
  unread: "خوانده نشده",
  reading: "در حال مطالعه",
  done: "خوانده شد",
};

const CALLOUT_FA = {
  fact: "واقعیت تأییدشده",
  theory: "نظریه علمی",
  hypothesis: "فرضیه",
  warning: "هشدار",
  note: "یادداشت",
};

const $ = (sel) => document.querySelector(sel);

function h(tag, attrs, ...children) {
  const node = document.createElement(tag);
  for (const [key, value] of Object.entries(attrs || {})) {
    if (value === null || value === undefined || value === false) continue;
    if (key === "class") node.className = value;
    else if (key === "text") node.textContent = value;
    else if (key === "html") node.innerHTML = value;
    else if (key.startsWith("on") && typeof value === "function") node.addEventListener(key.slice(2).toLowerCase(), value);
    else if (key === "dataset") Object.assign(node.dataset, value);
    else node.setAttribute(key, value === true ? "" : value);
  }
  for (const child of children.flat(Infinity)) {
    if (child === null || child === undefined || child === false) continue;
    node.append(child.nodeType ? child : document.createTextNode(String(child)));
  }
  return node;
}

async function api(path, options = {}) {
  const response = await fetch(path, {
    cache: "no-store",
    headers: { "Content-Type": "application/json", ...(options.headers || {}) },
    ...options,
  });
  let data = {};
  try {
    data = await response.json();
  } catch (_) {
    data = {};
  }
  if (!response.ok) {
    const error = new Error(data.detail || `خطای سرور (${response.status})`);
    error.status = response.status;
    error.data = data;
    throw error;
  }
  return data;
}

function formatDate(value) {
  if (!value) return "";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  try {
    return new Intl.DateTimeFormat("fa-IR", { dateStyle: "medium", timeStyle: "short" }).format(date);
  } catch (_) {
    return date.toISOString();
  }
}

function toast(message) {
  const box = $("#toast");
  box.textContent = message;
  box.hidden = false;
  clearTimeout(toast._timer);
  toast._timer = setTimeout(() => {
    box.hidden = true;
  }, 2600);
}

async function copyText(text, label = "متن کپی شد") {
  try {
    await navigator.clipboard.writeText(text);
    toast(label);
  } catch (_) {
    const area = document.createElement("textarea");
    area.value = text;
    document.body.append(area);
    area.select();
    document.execCommand("copy");
    area.remove();
    toast(label);
  }
}

function navigate(path) {
  history.pushState({}, "", path);
  route();
  render();
  document.body.classList.remove("nav-open");
}

function route() {
  stopPolling();
  state.viewVersion = null;
  state.searchTerm = "";
  const path = decodeURIComponent(location.pathname);
  state.library = path === "/library";
  if (path.startsWith("/v/")) {
    state.contentId = path.slice(3);
    state.conversationId = null;
  } else if (path.startsWith("/c/")) {
    state.conversationId = path.slice(3);
    state.contentId = null;
  } else {
    state.contentId = null;
    state.conversationId = null;
  }
}

/* ---------------- sidebar ---------------- */

function renderSidebar() {
  const list = $("#conversationList");
  list.replaceChildren();
  if (!state.conversations.length) {
    list.append(h("div", { class: "empty" }, "هنوز مکالمه‌ای ثبت نشده است."));
    return;
  }
  for (const conv of state.conversations) {
    const active = conv.id === state.conversationId || (state.content && conv.id === state.content.conversation_id);
    list.append(
      h(
        "button",
        {
          class: "conv-item" + (active ? " active" : ""),
          onclick: () => navigate(`/c/${encodeURIComponent(conv.id)}`),
        },
        h("span", { text: conv.title || conv.id }),
        h("span", { class: "conv-meta", text: `${conv.content_count} محتوا · ${formatDate(conv.updated_at)}` })
      )
    );
  }
}

/* ---------------- views ---------------- */

async function render() {
  const main = $("#main");
  main.replaceChildren(h("div", { class: "loading" }, "در حال بارگذاری…"));
  $("#toc").replaceChildren();
  $(".layout").classList.toggle("no-toc", !state.contentId);
  try {
    await loadConversations();
    renderSidebar();
    if (state.contentId) {
      const params = new URLSearchParams(location.search);
      const version = params.get("version");
      await renderContent(state.contentId, version ? Number(version) : null);
    } else if (state.conversationId) await renderConversation(state.conversationId);
    else if (state.library) await renderLibrary();
    else await renderHome();
  } catch (error) {
    main.replaceChildren(
      h("div", { class: "error-box" }, `بارگذاری ناموفق بود: ${error.message}`)
    );
  }
}

async function loadConversations() {
  const data = await api("/api/conversations");
  state.conversations = data.conversations || [];
}

async function renderLibrary() {
  document.title = "کتابخانه مطالعاتی — پنل دانش";
  const main = $("#main");
  const data = await api("/api/contents");
  const books = (data.contents || []).filter((item) => item.kind === "book");
  main.replaceChildren(
    h("section", { class: "content-head" }, h("h1", { text: "کتابخانه مطالعاتی" }), h("p", { class: "content-sub", text: "پژوهش‌های کتاب، فراداده و وضعیت دسترسی" }))
  );
  if (!books.length) {
    main.append(h("div", { class: "empty" }, "هنوز کتابی در پنل ثبت نشده است."));
    return;
  }
  const guide = h(
    "aside",
    { class: "library-guide" },
    h("h2", {}, "کتاب تازه اضافه کن"),
    h(
      "p",
      {},
      "این صفحه فقط پژوهش‌های کتاب را نشان می‌دهد. فراداده از Open Library خوانده می‌شود و هر فیلد ناموجود با «ثبت نشده» علامت می‌خورد."
    ),
    h(
      "ul",
      {},
      h("li", {}, "در چت بخواهید پژوهش کتاب بسازید؛ عامل آن را با شناسه مکالمه در پنل منتشر می‌کند."),
      h("li", {}, "برای مقاله، ترجمه و گالری، صفحه خانه را ببینید."),
      h("li", {}, "یادداشت‌ها در پایان هر محتوا ذخیره می‌شوند.")
    ),
    h("button", { class: "tool-btn", onclick: () => navigate("/") }, "بازگشت به خانه")
  );
  main.append(h("div", { class: "library-grid" }, h("div", { class: "cards library-cards" }, books.map(contentCard)), guide));
}

async function renderHome() {
  document.title = "پنل دانش — دستیار دومحیطی";
  const main = $("#main");
  const data = await api("/api/contents");
  const contents = data.contents || [];
  main.replaceChildren();

  main.append(
    h(
      "section",
      { class: "hero" },
      h("h1", {}, "دانش، جدا از گفت‌وگو"),
      h(
        "p",
        {},
        "چت اصلی برای پرسش و تصمیم است. هر زمان پاسخ به تصویر، ترجمه، جدول، نمودار یا پژوهش چندبخشی نیاز داشته باشد، محتوای کامل اینجا ساخته و نگه‌داری می‌شود."
      )
    )
  );

  if (!contents.length) {
    main.append(
      h("div", { class: "empty" }, "هنوز محتوایی منتشر نشده است. از چت بخواهید محتوای مفصلی بسازد.")
    );
    return;
  }

  const books = contents.filter((item) => item.kind === "book");
  const others = contents.filter((item) => item.kind !== "book");
  const latest = others.length ? others : contents;
  main.append(
    h("div", { class: "section-head" }, h("h2", {}, "تازه‌ترین محتواها"), h("span", { class: "hint" }, `${latest.length} مورد`))
  );
  main.append(h("div", { class: "cards" }, latest.map(contentCard)));

  if (books.length) {
    main.append(
      h("div", { class: "section-head" }, h("h2", {}, "کتابخانه مطالعاتی"), h("span", { class: "hint" }, `${books.length} کتاب`))
    );
    main.append(h("div", { class: "cards" }, books.map(contentCard)));
  }
}

function contentCard(item) {
  const conv = state.conversations.find((c) => c.id === item.conversation_id);
  return h(
    "article",
    { class: "card", onclick: () => navigate(`/v/${encodeURIComponent(item.id)}`) },
    h(
      "div",
      { class: "card-top" },
      h("span", { class: "badge kind", text: KIND_FA[item.kind] || item.kind }),
      h("span", { class: `badge status-${item.status}`, text: STATUS_FA[item.status] || item.status }),
      item.kind === "book"
        ? h("span", { class: "badge read-status", text: READ_FA[(item.meta || {}).reading_status] || READ_FA.unread })
        : null
    ),
    h("h3", { text: item.title }),
    item.subtitle ? h("p", { text: item.subtitle }) : null,
    h(
      "div",
      { class: "card-foot" },
      h("span", { text: conv ? conv.title : item.conversation_id }),
      h("span", { text: formatDate(item.updated_at) })
    )
  );
}

async function renderConversation(conversationId) {
  const main = $("#main");
  const data = await api(`/api/conversations/${encodeURIComponent(conversationId)}/contents`);
  const contents = data.contents || [];
  const conv = state.conversations.find((c) => c.id === conversationId);
  document.title = `${conv ? conv.title : conversationId} — پنل دانش`;
  main.replaceChildren();

  main.append(
    h(
      "section",
      { class: "content-head" },
      h("div", { class: "breadcrumb" }, h("a", { href: "/", "data-nav": true }, "خانه"), " / مکالمه"),
      h("h1", { text: conv ? conv.title : conversationId }),
      h("p", { class: "content-sub", text: `شناسه مکالمه: ${conversationId}` })
    )
  );

  if (!contents.length) {
    main.append(h("div", { class: "empty" }, "این مکالمه هنوز محتوایی در پنل ندارد."));
    return;
  }
  main.append(h("div", { class: "cards" }, contents.map(contentCard)));
}

/* ---------------- content ---------------- */

async function renderContent(contentId, version = null) {
  const main = $("#main");
  const detail = await api(`/api/contents/${encodeURIComponent(contentId)}`);
  let doc = detail.content;
  if (version) {
    const old = await api(`/api/contents/${encodeURIComponent(contentId)}/versions/${version}`);
    doc = old.content;
  }
  state.content = doc;
  document.title = `${doc.title} — پنل دانش`;
  state.notes = detail.notes || [];
  state.versions = detail.versions || [];
  state.viewVersion = version;
  state.mode = "both";
  state.showGlossary = true;
  state.showAnalysis = true;
  if (!state.conversationId) state.conversationId = doc.conversation_id;
  (doc.blocks || []).forEach((block, index) => {
    if (block.type === "heading" && !block.id) block.id = `h-${index}`;
  });

  main.replaceChildren();
  const conv = state.conversations.find((c) => c.id === doc.conversation_id);

  const head = h(
    "header",
    { class: "content-head" },
    h(
      "div",
      { class: "breadcrumb" },
      h("a", { href: "/" }, "خانه"),
      " / ",
      h(
        "a",
        { href: `/c/${encodeURIComponent(doc.conversation_id)}` },
        conv ? conv.title : doc.conversation_id
      )
    ),
    h("h1", { text: doc.title }),
    doc.subtitle ? h("p", { class: "content-sub", text: doc.subtitle }) : null,
    h(
      "div",
      { class: "content-meta" },
      h("span", { class: "badge kind", text: KIND_FA[doc.kind] || doc.kind }),
      h("span", { class: `badge status-${doc.status}`, text: STATUS_FA[doc.status] || doc.status }),
      h("span", { class: "badge", text: `نسخه ${doc.version || 1}` }),
      doc.meta && doc.meta.translated_from ? h("span", { class: "badge", text: "ترجمهٔ آزاد" }) : null,
      h("span", { class: "badge", text: formatDate(doc.updated_at) })
    )
  );

  main.append(head);
  if (doc.kind === "book" && !version) main.append(readingStatusControl(doc));

  main.append(buildToolbar(doc));
  if (state.viewVersion) {
    main.append(
      h(
        "div",
        { class: "version-banner" },
        h("span", { text: `در حال نمایش نسخه ${state.viewVersion} (فقط خواندنی).` }),
        h("button", { class: "tool-btn", onclick: () => navigate(`/v/${encodeURIComponent(doc.id)}`) }, "بازگشت به نسخه فعلی")
      )
    );
  }
  if (!state.viewVersion && doc.status === "generating") {
    main.append(
      h(
        "div",
        { class: "generation-banner" },
        h("span", { class: "pulse" }),
        h("span", { text: "محتوا در حال تولید است؛ بخش‌های جدید خودکار اضافه می‌شوند." }),
        h("button", { class: "tool-btn", onclick: () => renderContent(contentId) }, "به‌روزرسانی")
      )
    );
  }

  const article = h("article", { class: "article", id: "article" });
  article.append(buildInlineToc(doc));
  renderBlocks(article, doc.blocks || [], doc);
  const hasSourcesBlock = (doc.blocks || []).some((block) => block.type === "sources");
  if (doc.sources && doc.sources.length && !hasSourcesBlock) article.append(buildSourcesSection(doc.sources));
  if (!version) article.append(buildNotesSection(doc));
  main.append(article);

  buildToc(doc);
  applyModes();
  wireImageZoom(article);
  wireCopyButtons(article);
  renderSidebar();
  if (!state.viewVersion && doc.status === "generating") startPolling(contentId);
}

function readingStatusControl(doc) {
  const current = (doc.meta && doc.meta.reading_status) || "unread";
  const select = h(
    "select",
    {
      onchange: async (event) => {
        const value = event.target.value;
        try {
          await api(`/api/contents/${encodeURIComponent(doc.id)}`, {
            method: "PATCH",
            body: JSON.stringify({ meta: { ...(doc.meta || {}), reading_status: value } }),
          });
          doc.meta = { ...(doc.meta || {}), reading_status: value };
          toast("وضعیت مطالعه ذخیره شد");
        } catch (error) {
          toast(`ذخیره نشد: ${error.message}`);
        }
      },
    },
    h("option", { value: "unread", selected: current === "unread" }, "خوانده نشده"),
    h("option", { value: "reading", selected: current === "reading" }, "در حال مطالعه"),
    h("option", { value: "done", selected: current === "done" }, "خوانده شد")
  );
  return h("div", { class: "reading-status" }, h("span", { text: "وضعیت مطالعه:" }), select);
}

function buildToolbar(doc) {
  const bar = h("div", { class: "content-toolbar" });
  const searchInput = h("input", {
    type: "search",
    placeholder: "جست‌وجو در متن…",
    "aria-label": "جست‌وجو در متن",
  });
  const counter = h("span", { class: "count", text: "" });
  searchInput.addEventListener("input", () => runSearch(searchInput.value, counter));
  searchInput.addEventListener("keydown", (event) => {
    if (event.key === "Enter") {
      event.preventDefault();
      stepMatch(event.shiftKey ? -1 : 1);
    }
  });
  bar.append(
    h("div", { class: "search-box" }, h("span", { text: "⌕" }), searchInput, counter,
      h("button", { class: "link-btn", onclick: () => stepMatch(-1) }, "قبلی"),
      h("button", { class: "link-btn", onclick: () => stepMatch(1) }, "بعدی"))
  );

  if (doc.kind === "translation") {
    const modes = [
      ["both", "دوزبانه"],
      ["target", "فقط ترجمه"],
      ["source", "فقط متن اصلی"],
    ];
    const group = h("div", { class: "search-box" });
    for (const [value, label] of modes) {
      group.append(
        h(
          "button",
          {
            class: "link-btn mode-btn" + (value === "both" ? " active" : ""),
            dataset: { mode: value },
            onclick: (event) => {
              state.mode = value;
              group.querySelectorAll(".mode-btn").forEach((b) => b.classList.toggle("active", b === event.currentTarget));
              applyModes();
            },
          },
          label
        )
      );
    }
    bar.append(group);
    bar.append(
      toggleButton("واژه‌نامه", true, (on) => {
        state.showGlossary = on;
        applyModes();
      }),
      toggleButton("تحلیل", true, (on) => {
        state.showAnalysis = on;
        applyModes();
      })
    );
  }

  bar.append(
    h("button", { class: "tool-btn", onclick: () => copyText(articlePlainText(), "کل متن کپی شد") }, "کپی متن"),
    h(
      "button",
      {
        class: "tool-btn",
        onclick: () => copyText(`${location.origin}/v/${encodeURIComponent(doc.id)}`, "لینک کپی شد"),
      },
      "کپی لینک"
    ),
    h(
      "button",
      {
        class: "tool-btn",
        onclick: () => downloadJson(doc),
      },
      "خروجی JSON"
    ),
    h(
      "button",
      {
        class: "tool-btn",
        onclick: () => window.open(`/e/${encodeURIComponent(doc.id)}`, "_blank", "noopener"),
      },
      "خروجی وب"
    ),
    h(
      "button",
      {
        class: "tool-btn",
        onclick: () => document.getElementById("notes")?.scrollIntoView({ behavior: "smooth" }),
      },
      "یادداشت"
    ),
    h(
      "button",
      {
        class: "tool-btn",
        onclick: () => openTranslateDialog(doc),
      },
      doc.meta && doc.meta.translated_from ? "بازبینی ترجمه" : "ترجمه با دستیار"
    )
  );

  if (state.versions.length > 1) {
    const select = h(
      "select",
      {
        onchange: (event) => {
          const value = event.target.value;
          if (value === "current") navigate(`/v/${encodeURIComponent(doc.id)}`);
          else navigate(`/v/${encodeURIComponent(doc.id)}?version=${value}`);
        },
      },
      h("option", { value: "current", selected: !state.viewVersion }, "نسخه فعلی"),
      state.versions.map((item) =>
        h(
          "option",
          { value: String(item.version), selected: Number(state.viewVersion) === item.version },
          `نسخه ${item.version} — ${formatDate(item.created_at)}`
        )
      )
    );
    bar.append(select);
  }
  return bar;
}

function toggleButton(label, initial, onChange) {
  let on = initial;
  const button = h("button", { class: "tool-btn active" }, label);
  button.addEventListener("click", () => {
    on = !on;
    button.classList.toggle("active", on);
    onChange(on);
  });
  return button;
}

function downloadJson(doc) {
  const blob = new Blob([JSON.stringify(doc, null, 2)], { type: "application/json;charset=utf-8" });
  const url = URL.createObjectURL(blob);
  const link = h("a", { href: url, download: `${doc.id}.json` });
  document.body.append(link);
  link.click();
  link.remove();
  URL.revokeObjectURL(url);
}

function articlePlainText() {
  const article = document.getElementById("article");
  if (!article) return "";
  const clone = article.cloneNode(true);
  clone.querySelectorAll(".copy-btn, .section-toggle, .toc-inline").forEach((node) => node.remove());
  return clone.innerText;
}

/* ---------------- blocks ---------------- */

function renderBlocks(container, blocks, doc) {
  let section = null;
  for (const block of blocks) {
    if (block.type === "heading" && Number(block.level || 2) <= 2) {
      section = h("section", { class: "section", id: block.id || undefined });
      const toggle = h("button", { class: "section-toggle", type: "button" }, "▾ جمع کردن");
      const heading = h(`h${Math.min(Math.max(Number(block.level || 2), 2), 3)}`, { id: block.id || undefined, text: block.text || "" });
      heading.append(toggle);
      toggle.addEventListener("click", () => {
        const collapsed = section.classList.toggle("collapsed");
        toggle.textContent = collapsed ? "▸ باز کردن" : "▾ جمع کردن";
      });
      section.append(heading);
      container.append(section);
      continue;
    }
    const node = renderBlock(block, doc);
    if (!node) continue;
    if (section) section.append(node);
    else container.append(node);
  }
}

function renderBlock(block, doc) {
  switch (block.type) {
    case "heading": {
      const level = Math.min(Math.max(Number(block.level || 3), 2), 4);
      return h(`h${level}`, { id: block.id || undefined, text: block.text || "" });
    }
    case "paragraph":
      return h("p", { class: "block-paragraph", dir: "auto", text: block.text || "" });
    case "list": {
      const list = h(block.ordered ? "ol" : "ul");
      for (const item of block.items || []) {
        list.append(h("li", { dir: "auto", text: typeof item === "string" ? item : JSON.stringify(item) }));
      }
      return list;
    }
    case "table": {
      const table = h("table");
      if (block.caption) table.append(h("caption", { text: block.caption }));
      if (block.headers) {
        table.append(h("thead", {}, h("tr", {}, block.headers.map((cell) => h("th", { text: cell })))));
      }
      const body = h("tbody");
      for (const row of block.rows || []) {
        body.append(h("tr", {}, (Array.isArray(row) ? row : [row]).map((cell) => h("td", { dir: "auto", text: String(cell) }))));
      }
      table.append(body);
      return h("div", { class: "table-wrap block-table" }, table);
    }
    case "image":
      return block.image ? figureFor(block.image, block.caption) : null;
    case "gallery": {
      const gallery = h("div", { class: "gallery block-gallery" });
      for (const image of block.images || []) gallery.append(figureFor(image, image.title));
      return gallery;
    }
    case "diagram": {
      const fig = h("figure", { class: "block-diagram" });
      const box = h("div", { class: "diagram" });
      box.innerHTML = block.svg || "";
      if (block.svg_mobile) {
        box.classList.add("has-mobile");
        const mobile = h("div", { class: "diagram-mobile" });
        mobile.innerHTML = block.svg_mobile;
        box.append(mobile);
      }
      fig.append(box);
      if (block.caption) fig.append(h("figcaption", { text: block.caption }));
      if (block.note) fig.append(h("div", { class: "diagram-note", text: block.note }));
      return fig;
    }
    case "callout":
      return h(
        "div",
        { class: `callout block-callout ${block.variant || "note"}` },
        h("div", { class: "callout-title", text: block.title || CALLOUT_FA[block.variant] || "یادداشت" }),
        h("p", { dir: "auto", text: block.text || "" })
      );
    case "quote":
      return h("blockquote", { class: "quote block-quote" }, h("p", { dir: "auto", text: block.text || "" }), block.cite ? h("cite", { text: block.cite }) : null);
    case "bilingual": {
      const box = h("div", { class: "bilingual block-bilingual" });
      for (const row of block.rows || []) {
        const source = Array.isArray(row) ? row[0] : row.source;
        const target = Array.isArray(row) ? row[1] : row.target;
        box.append(
          h(
            "div",
            { class: "bilingual-row" },
            h("div", { class: "tgt", text: target || "" }),
            h("div", { class: "src", lang: "en", dir: "ltr", text: source || "" })
          )
        );
      }
      return box;
    }
    case "glossary": {
      const box = h("div", { class: "glossary block-glossary" });
      for (const item of block.items || []) {
        box.append(
          h(
            "div",
            { class: "glossary-item" },
            h("div", { class: "glossary-term", text: item.term || "" }),
            item.en ? h("div", { class: "glossary-en", text: item.en }) : null,
            h("div", { class: "glossary-def", text: item.definition || "" })
          )
        );
      }
      return box;
    }
    case "analysis": {
      const box = h("div", { class: "analysis block-analysis" }, h("div", { class: "analysis-title", text: "توضیحات و تحلیل" }));
      for (const paragraph of String(block.text || "").split(/\n{2,}/)) {
        if (paragraph.trim()) box.append(h("p", { text: paragraph.trim() }));
      }
      return box;
    }
    case "sources":
      return buildSourcesSection(block.items || [], "block-sources", false);
    case "files": {
      const box = h("div", { class: "files block-files" });
      if (block.title) box.append(h("h3", { class: "files-title", text: block.title }));
      for (const file of block.items || []) {
        const body = h(
          "span",
          { class: "file-body" },
          h("span", { class: "file-name", text: file.title || file.url || "سند بدون عنوان" }),
          file.kind || file.size
            ? h("span", { class: "file-meta", text: [file.kind, file.size].filter(Boolean).join(" · ") })
            : null,
          file.note ? h("span", { class: "file-note", text: file.note }) : null,
          file.url ? h("span", { class: "src-url", text: file.url }) : null
        );
        box.append(
          file.url
            ? h("a", { class: "file-item", href: file.url, target: "_blank", rel: "noopener" }, h("span", { class: "file-icon", text: "⇩" }), body)
            : h("div", { class: "file-item" }, h("span", { class: "file-icon", text: "⇩" }), body)
        );
      }
      return box;
    }
    case "divider":
      return h("hr");
    default:
      return h("p", { class: "muted", text: `[بلوک ناشناخته: ${block.type}]` });
  }
}

function attributionList(image) {
  const dl = h("dl", { class: "attribution" });
  const rows = [
    ["عنوان", image.title],
    ["پدیدآور", image.author],
    ["مجوز", image.license],
    ["منبع", image.site],
    ["تاریخ بازیابی", image.retrieved_at],
    ["یادداشت", image.note],
  ];
  for (const [label, value] of rows) {
    if (!value) continue;
    let dd;
    if (label === "مجوز" && image.license_url) {
      dd = h("dd", {}, h("a", { href: image.license_url, target: "_blank", rel: "noopener", text: value }));
    } else if (label === "منبع" && image.page_url) {
      dd = h("dd", {}, h("a", { href: image.page_url, target: "_blank", rel: "noopener", text: value }));
    } else {
      dd = h("dd", { text: value });
    }
    if (label === "یادداشت" && !image.verified) dd.classList.add("unverified");
    dl.append(h("dt", { text: label }), dd);
  }
  if (image.source_url) {
    dl.append(
      h("dt", { text: "فایل اصلی" }),
      h("dd", {}, h("a", { href: image.source_url, target: "_blank", rel: "noopener", text: "مشاهده در منبع" })),
    );
  }
  return dl;
}

function figureFor(image, caption) {
  const fig = h("figure", { class: `block-image${image.compact ? " compact" : ""}` });
  if (image.url) {
    const img = h("img", {
      src: image.thumb_url || image.url,
      alt: image.alt || image.title || caption || "تصویر",
      loading: "lazy",
      dataset: { full: image.url, caption: caption || image.title || "" },
    });
    fig.append(img);
  }
  const cap = h("figcaption");
  cap.append(h("span", { text: caption || image.title || "" }));
  if (image.animated) cap.append(h("span", { class: "animated-tag", text: "GIF متحرک" }));
  if (image.kind === "generated") cap.append(h("span", { class: "generated-tag", text: "تولیدشده با هوش مصنوعی" }));
  if (image.kind !== "generated" && !image.verified) cap.append(h("span", { class: "unverified-badge", text: "تأیید نشده" }));
  fig.append(cap);

  const attribution = attributionList(image);
  if (image.compact) {
    const credit = h("div", { class: "credit-line" });
    credit.append(h("span", { text: "تصویر: " }));
    const bits = [image.author, image.license, image.site].filter(Boolean);
    credit.append(h("span", { text: bits.join(" · ") || "منبع نامشخص" }));
    fig.append(credit);
    const details = h("details", { class: "credit-details" });
    details.append(h("summary", { text: "منبع و مجوز" }), attribution);
    fig.append(details);
  } else {
    fig.append(attribution);
  }
  return fig;
}
function buildSourcesSection(sources, extraClass = "", withTitle = true) {
  const section = h("section", { class: `block-sources ${extraClass}`.trim() });
  if (withTitle) section.append(h("h2", { text: "منابع" }));
  const list = h("ol", { class: "sources" });
  for (const source of sources) {
    const li = h("li");
    if (source.url) {
      li.append(h("a", { href: source.url, target: "_blank", rel: "noopener", text: source.title || source.url }));
    } else {
      li.append(h("span", { text: source.title || "بدون عنوان" }));
    }
    if (source.url) li.append(h("span", { class: "src-url", text: source.url }));
    if (source.publisher) li.append(h("span", { class: "src-pub", text: source.publisher }));
    if (source.accessed) li.append(h("span", { class: "src-pub", text: `دسترسی: ${source.accessed}` }));
    if (source.note) li.append(h("span", { class: "src-pub", text: source.note }));
    list.append(li);
  }
  section.append(list);
  return section;
}

/* ---------------- toc / modes / notes ---------------- */

function headingsOf(doc) {
  return (doc.blocks || []).filter((b) => b.type === "heading" && b.text);
}

function buildToc(doc) {
  const toc = $("#toc");
  toc.replaceChildren();
  const headings = headingsOf(doc);
  if (!headings.length) {
    toc.append(h("div", { class: "faint", text: "بدون سرفصل" }));
    return;
  }
  headings.forEach((heading, index) => {
    if (!heading.id) heading.id = `h-${index}`;
    toc.append(
      h(
        "a",
        {
          href: `#${heading.id}`,
          class: `level-${Math.min(Number(heading.level || 2), 3)}`,
          onclick: (event) => {
            event.preventDefault();
            document.getElementById(heading.id)?.scrollIntoView({ behavior: "smooth", block: "start" });
          },
        },
        heading.text
      )
    );
  });
}

function buildInlineToc(doc) {
  const headings = headingsOf(doc);
  const details = h("details", { class: "toc-inline" });
  details.append(h("summary", { text: "فهرست مطالب" }));
  const nav = h("div", { class: "toc" });
  headings.forEach((heading, index) => {
    if (!heading.id) heading.id = `h-${index}`;
    nav.append(
      h(
        "a",
        {
          href: `#${heading.id}`,
          class: `level-${Math.min(Number(heading.level || 2), 3)}`,
          onclick: (event) => {
            event.preventDefault();
            document.getElementById(heading.id)?.scrollIntoView({ behavior: "smooth", block: "start" });
          },
        },
        heading.text
      )
    );
  });
  details.append(nav);
  return details;
}

function applyModes() {
  const article = document.getElementById("article");
  if (!article) return;
  article.classList.remove("mode-both", "mode-target", "mode-source");
  article.classList.add(`mode-${state.mode}`);
  for (const node of article.querySelectorAll(".block-glossary")) {
    node.classList.toggle("hidden-mode", !state.showGlossary);
  }
  for (const node of article.querySelectorAll(".block-analysis")) {
    node.classList.toggle("hidden-mode", !state.showAnalysis);
  }
}

function buildNotesSection(doc) {
  const section = h("section", { class: "notes-inline", id: "notes" });
  section.append(h("h2", { text: "یادداشت‌های من" }));
  const list = h("div", { class: "notes-list" });
  const refresh = async () => {
    try {
      const data = await api(`/api/contents/${encodeURIComponent(doc.id)}/notes`);
      state.notes = data.notes || [];
      renderNotes(list, doc);
    } catch (error) {
      list.append(h("div", { class: "error-box", text: `یادداشت‌ها بارگذاری نشد: ${error.message}` }));
    }
  };

  const textarea = h("textarea", { placeholder: "یادداشت خود را بنویسید…", "aria-label": "یادداشت جدید" });
  const form = h(
    "form",
    {
      class: "note-form",
      onsubmit: async (event) => {
        event.preventDefault();
        const text = textarea.value.trim();
        if (!text) return;
        try {
          await api(`/api/contents/${encodeURIComponent(doc.id)}/notes`, {
            method: "POST",
            body: JSON.stringify({ text }),
          });
          textarea.value = "";
          toast("یادداشت ذخیره شد");
          await refresh();
        } catch (error) {
          toast(`ذخیره نشد: ${error.message}`);
        }
      },
    },
    textarea,
    h("button", { class: "tool-btn", type: "submit" }, "ذخیره یادداشت")
  );
  section.append(form);
  section.append(list);
  renderNotes(list, doc);
  return section;
}

function renderNotes(list, doc) {
  list.replaceChildren();
  if (!state.notes.length) {
    list.append(h("div", { class: "faint", text: "هنوز یادداشتی ثبت نشده است." }));
    return;
  }
  for (const note of state.notes) {
    const item = h("div", { class: "note-item" }, h("div", { text: note.text }), h("span", { class: "note-date", text: formatDate(note.created_at) }));
    item.append(
      h(
        "button",
        {
          class: "note-del",
          title: "حذف یادداشت",
          onclick: async () => {
            try {
              await api(`/api/notes/${note.id}`, { method: "DELETE" });
              state.notes = state.notes.filter((n) => n.id !== note.id);
              renderNotes(list, doc);
              toast("یادداشت حذف شد");
            } catch (error) {
              toast(`حذف نشد: ${error.message}`);
            }
          },
        },
        "×"
      )
    );
    list.append(item);
  }
}

/* ---------------- search / images / copy ---------------- */

function clearSearch(article) {
  for (const mark of article.querySelectorAll("mark")) {
    mark.replaceWith(document.createTextNode(mark.textContent));
  }
  article.normalize();
}

function runSearch(term, counter) {
  const article = document.getElementById("article");
  if (!article) return;
  clearSearch(article);
  state.matches = [];
  state.matchIndex = -1;
  state.searchTerm = term.trim();
  if (!state.searchTerm) {
    counter.textContent = "";
    return;
  }
  const needle = state.searchTerm.toLocaleLowerCase("fa");
  const walker = document.createTreeWalker(article, NodeFilter.SHOW_TEXT, {
    acceptNode: (node) => {
      if (!node.nodeValue.trim()) return NodeFilter.FILTER_REJECT;
      const parent = node.parentElement;
      if (!parent) return NodeFilter.FILTER_REJECT;
      if (parent.closest("script,style,svg,.attribution,.diagram-note")) return NodeFilter.FILTER_REJECT;
      return NodeFilter.FILTER_ACCEPT;
    },
  });
  const textNodes = [];
  while (walker.nextNode()) textNodes.push(walker.currentNode);

  for (const node of textNodes) {
    const text = node.nodeValue;
    const lower = text.toLocaleLowerCase("fa");
    let index = lower.indexOf(needle);
    if (index === -1) continue;
    const fragment = document.createDocumentFragment();
    let cursor = 0;
    while (index !== -1) {
      fragment.append(document.createTextNode(text.slice(cursor, index)));
      const mark = document.createElement("mark");
      mark.textContent = text.slice(index, index + needle.length);
      fragment.append(mark);
      state.matches.push(mark);
      cursor = index + needle.length;
      index = lower.indexOf(needle, cursor);
    }
    fragment.append(document.createTextNode(text.slice(cursor)));
    node.replaceWith(fragment);
  }
  counter.textContent = state.matches.length ? `${state.matches.length} مورد` : "یافت نشد";
  if (state.matches.length) stepMatch(1);
}

function stepMatch(direction) {
  if (!state.matches.length) return;
  if (state.matchIndex >= 0 && state.matches[state.matchIndex]) {
    state.matches[state.matchIndex].classList.remove("current");
  }
  state.matchIndex = (state.matchIndex + direction + state.matches.length) % state.matches.length;
  const current = state.matches[state.matchIndex];
  current.classList.add("current");
  current.scrollIntoView({ behavior: "smooth", block: "center" });
}

function wireImageZoom(article) {
  for (const img of article.querySelectorAll("figure img")) {
    img.addEventListener("click", () => {
      const lightbox = $("#lightbox");
      const target = $("#lightboxImg");
      target.src = img.dataset.full || img.src;
      target.alt = img.alt || "";
      $("#lightboxCaption").textContent = img.dataset.caption || img.alt || "";
      lightbox.hidden = false;
    });
  }
}

function wireCopyButtons(article) {
  const targets = article.querySelectorAll("p.block-paragraph, li");
  for (const node of targets) {
    const plain = node.textContent;
    const button = h("button", {
      class: "copy-btn",
      type: "button",
      title: "کپی این بخش",
      onclick: (event) => {
        event.stopPropagation();
        copyText(plain, "بخش کپی شد");
      },
    }, "کپی");
    node.append(button);
  }
}

/* ---------------- polling / status modal ---------------- */

function startPolling(contentId) {
  stopPolling();
  state.pollTimer = setTimeout(async () => {
    try {
      const data = await api(`/api/contents/${encodeURIComponent(contentId)}`);
      if (data.content && data.content.status !== "generating") {
        toast("تولید محتوا کامل شد");
      }
      await renderContent(contentId);
    } catch (_) {
      state.pollTimer = setTimeout(() => startPolling(contentId), 5000);
    }
  }, 3500);
}

function stopPolling() {
  if (state.pollTimer) clearTimeout(state.pollTimer);
  state.pollTimer = null;
}

async function openStatus() {
  const modal = $("#statusModal");
  const body = $("#statusBody");
  modal.hidden = false;
  body.replaceChildren(h("div", { class: "loading" }, "در حال بررسی…"));
  try {
    const data = await api("/api/status");
    body.replaceChildren();
    body.append(h("h3", { text: "دسترسی سرویس‌ها" }));
    for (const provider of data.providers || []) {
      body.append(
        h(
          "div",
          { class: "status-row" },
          h("span", { class: `dot ${provider.ok ? "ok" : "bad"}` }),
          h("span", { text: provider.name }),
          h(
            "span",
            { class: "reason" },
            provider.ok ? `${provider.ms} میلی‌ثانیه` : `در دسترس نیست${provider.status ? ` (${provider.status})` : ""}`
          )
        )
      );
    }
    body.append(h("h3", { text: "قابلیت‌ها" }));
    for (const capability of data.capabilities || []) {
      body.append(
        h(
          "div",
          { class: "status-row" },
          h("span", { class: `dot ${capability.enabled ? "ok" : "off"}` }),
          h("span", { text: capability.title }),
          h("span", { class: "reason", text: capability.enabled ? "فعال" : capability.reason })
        )
      );
    }
    body.append(
      h("p", { class: "faint", style: "margin-top:14px" },
        "سرویس‌های پیش‌فرض (Wikimedia، Openverse، Open Library) رایگان و بدون کلیدند. تولید تصویر و ترجمه فقط با سرویس خارجی و کلید شما فعال می‌شوند؛ هزینه و سهمیه تابع ارائه‌دهنده است.")
    );
    body.append(
      h("p", { class: "faint", style: "margin-top:8px" },
        `حفاظت نوشتن: ${data.write_protected ? "فعال" : "غیرفعال (محیط محلی)"} · آخرین بررسی: ${formatDate(data.checked_at)}`)
    );
  } catch (error) {
    body.replaceChildren(h("div", { class: "error-box", text: `بررسی وضعیت ناموفق بود: ${error.message}` }));
  }
}

/* ---------------- translation dialog ---------------- */

function translationSource(doc) {
  const source = (doc.sources || [])[0];
  return source && source.url ? `${source.title} — ${source.url}` : "منبع اصلی در سند ثبت نشده است.";
}

function translationPrompt(doc) {
  const translated = Boolean(doc.meta && doc.meta.translated_from);
  const task = translated
    ? "ترجمهٔ فارسی موجود را با متن اصلی مقایسه کن، خطاها و ناهمواری‌ها را اصلاح کن و نسخهٔ روان‌تری بساز. لحن و ساختار مقاله حفظ شود."
    : "متن اصلی را به فارسی روان، دقیق و طبیعی ترجمه کن. ترجمه نباید ماشینی یا تحت‌اللفظی باشد و باید برای خوانندهٔ فارسی‌زبان قابل فهم باشد.";
  return [
    task,
    "",
    `عنوان: ${doc.title}`,
    `شناسهٔ محتوا: ${doc.id}`,
    `منبع اصلی: ${translationSource(doc)}`,
    "",
    "الزامات:",
    "- ادعاهای متافیزیکی را به‌عنوان دیدگاه نویسنده منتقل کن، نه واقعیت علمی تأییدشده.",
    "- منابع، نقل‌قول‌ها و نام‌های خاص را حفظ کن.",
    "- خروجی را به‌صورت JSON مطابق قرارداد پنل بده: kind=article، blocks (heading/paragraph/callout/table/glossary)، sources، meta.translated_from.",
    "- برای انتشار دوباره از همان شناسهٔ محتوا استفاده کن تا لینک و تاریخچه حفظ شود.",
  ].join("\n");
}

async function openTranslateDialog(doc) {
  const modal = $("#translateModal");
  const body = $("#translateBody");
  modal.hidden = false;
  body.replaceChildren(h("div", { class: "loading" }, "در حال بررسی وضعیت ترجمه…"));

  let capability = null;
  try {
    const data = await api("/api/status");
    capability = (data.capabilities || []).find((item) => item.id === "translation") || null;
  } catch (_) {
    capability = null;
  }

  body.replaceChildren();
  const translated = Boolean(doc.meta && doc.meta.translated_from);
  body.append(
    h(
      "p",
      { class: "translate-note" },
      translated
        ? `این محتوا از ${doc.meta.translated_from === "en" ? "انگلیسی" : doc.meta.translated_from} ترجمه شده است. ${doc.meta.translator ? `مترجم: ${doc.meta.translator}. ` : ""}${doc.meta.translation_note || ""}`
        : "برای ترجمهٔ روان، درخواست آمادهٔ زیر را کپی کنید و در چت دستیار بفرستید. عامل متن اصلی را می‌خواند، ترجمه می‌کند و خروجی را دوباره در همین پنل منتشر می‌کند."
    )
  );
  if (capability && !capability.enabled) {
    body.append(h("p", { class: "translate-note", text: `آداپتور ترجمهٔ خودکار: ${capability.reason}` }));
  }

  const prompt = h("textarea", { class: "translate-prompt", readonly: true, "aria-label": "درخواست ترجمه" });
  prompt.value = translationPrompt(doc);
  body.append(prompt);
  body.append(
    h(
      "div",
      { class: "translate-actions" },
      h("button", { class: "tool-btn", onclick: () => copyText(prompt.value, "درخواست ترجمه کپی شد") }, "کپی درخواست"),
      translated
        ? h("button", { class: "tool-btn", onclick: () => copyText(articlePlainText(), "متن فارسی کپی شد") }, "کپی متن فارسی")
        : null,
      (doc.sources || [])[0] && doc.sources[0].url
        ? h("a", { class: "tool-btn", href: doc.sources[0].url, target: "_blank", rel: "noopener" }, "باز کردن منبع")
        : null
    )
  );

  if (capability && capability.enabled) {
    body.append(h("h3", { text: "ترجمهٔ متن کوتاه با آداپتور" }));
    const excerpt = h("textarea", {
      class: "translate-prompt",
      placeholder: "متن انگلیسی را برای ترجمهٔ سریع اینجا بگذارید…",
      "aria-label": "متن برای ترجمه",
    });
    const result = h("div", { class: "translate-result", hidden: true });
    body.append(
      excerpt,
      h(
        "div",
        { class: "translate-actions" },
        h(
          "button",
          {
            class: "tool-btn",
            onclick: async () => {
              const text = excerpt.value.trim();
              if (!text) {
                toast("متنی برای ترجمه وارد نشده است");
                return;
              }
              result.hidden = false;
              result.textContent = "در حال ترجمه…";
              try {
                const data = await api("/api/translate", {
                  method: "POST",
                  body: JSON.stringify({ text, source_lang: "en", target_lang: "fa" }),
                });
                result.textContent = data.translation || "پاسخی دریافت نشد";
              } catch (error) {
                result.textContent = `ترجمه ناموفق بود: ${error.message}`;
              }
            },
          },
          "ترجمهٔ متن"
        )
      ),
      result
    );
  }
}

/* ---------------- boot ---------------- */

$("#printBtn").addEventListener("click", () => window.print());
$("#statusBtn").addEventListener("click", openStatus);
$("#statusClose").addEventListener("click", () => { $("#statusModal").hidden = true; });
$("#translateClose").addEventListener("click", () => { $("#translateModal").hidden = true; });
$("#translateModal").addEventListener("click", (event) => {
  if (event.target.id === "translateModal") $("#translateModal").hidden = true;
});
$("#menuBtn").addEventListener("click", () => document.body.classList.toggle("nav-open"));
$("#libraryBtn").addEventListener("click", () => navigate("/library"));
$("#lightboxClose").addEventListener("click", () => { $("#lightbox").hidden = true; });
$("#lightbox").addEventListener("click", (event) => {
  if (event.target.id === "lightbox") $("#lightbox").hidden = true;
});
document.addEventListener("keydown", (event) => {
  if (event.key === "Escape") {
    $("#lightbox").hidden = true;
    $("#statusModal").hidden = true;
    $("#translateModal").hidden = true;
    document.body.classList.remove("nav-open");
  }
});
document.addEventListener("click", (event) => {
  const link = event.target.closest("a[data-nav]");
  if (!link) return;
  const href = link.getAttribute("href");
  if (!href || !href.startsWith("/")) return;
  event.preventDefault();
  navigate(href);
});
window.addEventListener("popstate", () => {
  route();
  render();
});

route();
render();
