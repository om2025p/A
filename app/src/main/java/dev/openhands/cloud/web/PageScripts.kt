package dev.openhands.cloud.web

import org.json.JSONObject

/**
 * Read-only JavaScript used to inspect the page and to capture/restore scroll
 * positions. No JavaScript bridge is registered: results are returned through
 * evaluateJavascript callbacks only.
 */
object PageScripts {
    val INSPECT: String = """
        (function(){
          try {
            var P = /(?:sandbox|environment|runtime|workspace)[\s\S]{0,120}?(?:no longer available|no longer exists|has expired|is expired|was deleted|has been deleted|is unavailable|not available|has been terminated|was terminated)/i;
            var EXACT = /sandbox\s+no\s+longer\s+available/i;
            function clean(s){ return (s || '').replace(/\s+/g, ' ').trim(); }
            function textOf(el){ try { return clean(el.innerText || el.textContent || ''); } catch(e) { return ''; } }
            var out = [];
            var seen = {};
            function add(src, t){
              if (!t || t.length > 1500) return;
              if (!(P.test(t) || EXACT.test(t))) return;
              var k = src + '|' + t.slice(0, 180);
              if (seen[k]) return;
              seen[k] = 1;
              out.push({ source: src, text: t.slice(0, 600) });
            }
            var sel = '[role="alert"],[role="dialog"],[role="status"],[data-testid*="error"],[data-testid*="alert"],[data-testid*="toast"],[class*="toast"],[class*="error"],[class*="alert"]';
            var nodes = document.querySelectorAll(sel);
            for (var i = 0; i < nodes.length && i < 60; i++) add('container', textOf(nodes[i]));
            var title = clean(document.title || '');
            add('title', title);
            var bodyLen = 0;
            try {
              if (document.body) {
                bodyLen = (document.body.textContent || '').length;
                if (bodyLen > 0 && bodyLen < 2000 && document.body.childElementCount < 120) {
                  add('body-short', clean(document.body.textContent || ''));
                }
              }
            } catch(e) {}
            return JSON.stringify({
              url: location.href,
              title: title,
              bodyLength: bodyLen,
              candidates: out,
              visibility: (document.visibilityState || '')
            });
          } catch(e) { return JSON.stringify({ error: String(e) }); }
        })()
    """.trimIndent()

    val INSTALL_SCROLL_TRACKER: String = """
        (function(){
          try {
            if (window.__ohTrackerInstalled) return 'ok';
            window.__ohTrackerInstalled = true;
            window.__ohScroll = {};
            function keyOf(el){
              try {
                if (el === document.scrollingElement || el === document.documentElement) return 'window';
                var parts = [];
                var cur = el;
                var depth = 0;
                while (cur && cur.nodeType === 1 && depth < 5) {
                  var p = cur.tagName.toLowerCase();
                  if (cur.id) p += '#' + cur.id;
                  var dt = cur.getAttribute && cur.getAttribute('data-testid');
                  if (dt) p += '[data-testid="' + dt + '"]';
                  if (cur.className && typeof cur.className === 'string') {
                    var c = cur.className.trim().split(/\s+/).slice(0, 2).join('.');
                    if (c) p += '.' + c;
                  }
                  var idx = 0;
                  var sib = cur;
                  while ((sib = sib.previousElementSibling)) if (sib.tagName === cur.tagName) idx++;
                  p += ':' + idx;
                  parts.unshift(p);
                  cur = cur.parentElement;
                  depth++;
                }
                return parts.join('>');
              } catch(e) { return 'el'; }
            }
            var raf = 0;
            document.addEventListener('scroll', function(ev){
              var t = ev.target;
              if (!t || t.nodeType !== 1 || t === document.body) {
                t = document.scrollingElement || document.documentElement;
              }
              if (raf) return;
              raf = requestAnimationFrame(function(){
                raf = 0;
                try { if (t && t.scrollTop > 0) window.__ohScroll[keyOf(t)] = Math.round(t.scrollTop); } catch(e) {}
              });
            }, true);
            return 'ok';
          } catch(e) { return 'err'; }
        })()
    """.trimIndent()

    val CAPTURE_SCROLL: String = """
        (function(){
          try {
            function keyOf(el){
              try {
                if (el === document.scrollingElement || el === document.documentElement) return 'window';
                var parts = [];
                var cur = el;
                var depth = 0;
                while (cur && cur.nodeType === 1 && depth < 5) {
                  var p = cur.tagName.toLowerCase();
                  if (cur.id) p += '#' + cur.id;
                  var dt = cur.getAttribute && cur.getAttribute('data-testid');
                  if (dt) p += '[data-testid="' + dt + '"]';
                  if (cur.className && typeof cur.className === 'string') {
                    var c = cur.className.trim().split(/\s+/).slice(0, 2).join('.');
                    if (c) p += '.' + c;
                  }
                  var idx = 0;
                  var sib = cur;
                  while ((sib = sib.previousElementSibling)) if (sib.tagName === cur.tagName) idx++;
                  p += ':' + idx;
                  parts.unshift(p);
                  cur = cur.parentElement;
                  depth++;
                }
                return parts.join('>');
              } catch(e) { return 'el'; }
            }
            var out = [];
            var seen = {};
            function push(el){
              if (!el || el.scrollTop <= 0) return;
              var k = keyOf(el);
              if (seen[k]) return;
              seen[k] = 1;
              out.push({ key: k, index: out.length, top: Math.round(el.scrollTop) });
            }
            var se = document.scrollingElement || document.documentElement;
            push(se);
            var tracked = window.__ohScroll || {};
            for (var k in tracked) {
              if (Object.prototype.hasOwnProperty.call(tracked, k) && tracked[k] > 0 && !seen[k]) {
                seen[k] = 1;
                out.push({ key: k, index: out.length, top: Math.round(tracked[k]) });
              }
            }
            try {
              var pts = [[innerWidth / 2, innerHeight / 2], [innerWidth / 2, innerHeight * 0.8], [innerWidth / 2, innerHeight * 0.2]];
              for (var i = 0; i < pts.length; i++) {
                var els = document.elementsFromPoint(pts[i][0], pts[i][1]);
                for (var j = 0; j < els.length; j++) {
                  if (els[j] && els[j].scrollTop > 0) push(els[j]);
                  var p = els[j] && els[j].parentElement;
                  var guard = 0;
                  while (p && guard < 12) {
                    if (p.scrollTop > 0) push(p);
                    p = p.parentElement;
                    guard++;
                  }
                }
              }
            } catch(e) {}
            return JSON.stringify(out.slice(0, 12));
          } catch(e) { return '[]'; }
        })()
    """.trimIndent()

    fun restoreScroll(scrollJson: String): String = """
        (function(data){
          try {
            if (!data) return 0;
            data = JSON.parse(data);
            if (!data.length) return 0;
            function keyOf(el){
              try {
                if (el === document.scrollingElement || el === document.documentElement) return 'window';
                var parts = [];
                var cur = el;
                var depth = 0;
                while (cur && cur.nodeType === 1 && depth < 5) {
                  var p = cur.tagName.toLowerCase();
                  if (cur.id) p += '#' + cur.id;
                  var dt = cur.getAttribute && cur.getAttribute('data-testid');
                  if (dt) p += '[data-testid="' + dt + '"]';
                  if (cur.className && typeof cur.className === 'string') {
                    var c = cur.className.trim().split(/\s+/).slice(0, 2).join('.');
                    if (c) p += '.' + c;
                  }
                  var idx = 0;
                  var sib = cur;
                  while ((sib = sib.previousElementSibling)) if (sib.tagName === cur.tagName) idx++;
                  p += ':' + idx;
                  parts.unshift(p);
                  cur = cur.parentElement;
                  depth++;
                }
                return parts.join('>');
              } catch(e) { return 'el'; }
            }
            var byKey = {};
            var byIndex = {};
            for (var i = 0; i < data.length; i++) {
              byKey[data[i].key] = data[i].top;
              byIndex[data[i].index] = data[i].top;
            }
            var applied = 0;
            function apply(el){
              if (!el) return;
              var k = keyOf(el);
              if (Object.prototype.hasOwnProperty.call(byKey, k)) {
                try { el.scrollTop = byKey[k]; applied++; } catch(e) {}
              }
            }
            apply(document.scrollingElement || document.documentElement);
            var all = document.querySelectorAll('*');
            var n = Math.min(all.length, 1800);
            for (var j = 0; j < n; j++) {
              var el = all[j];
              if (el.scrollTop > 0 || el.scrollHeight > el.clientHeight + 40) apply(el);
            }
            if (applied === 0) {
              try {
                var pts = [[innerWidth / 2, innerHeight / 2], [innerWidth / 2, innerHeight * 0.8]];
                for (var p = 0; p < pts.length; p++) {
                  var els = document.elementsFromPoint(pts[p][0], pts[p][1]);
                  for (var q = 0; q < els.length; q++) {
                    var cur = els[q];
                    var guard = 0;
                    while (cur && guard < 12) {
                      if (cur.scrollTop >= 0 && cur.scrollHeight > cur.clientHeight + 40) {
                        var k = keyOf(cur);
                        if (Object.prototype.hasOwnProperty.call(byKey, k)) { cur.scrollTop = byKey[k]; applied++; }
                      }
                      cur = cur.parentElement;
                      guard++;
                    }
                  }
                }
              } catch(e) {}
            }
            return applied;
          } catch(e) { return -1; }
        })(${JSONObject.quote(scrollJson)})
    """.trimIndent()
}
