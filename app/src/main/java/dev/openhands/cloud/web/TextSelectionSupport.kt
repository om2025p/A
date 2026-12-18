package dev.openhands.cloud.web

import android.webkit.WebView

/**
 * Re-enables native long-press text selection on pages that opt out of it
 * with `user-select: none`. It only injects CSS and a capture-phase guard;
 * it never installs a JavaScript bridge.
 */
object TextSelectionSupport {
    private const val STYLE_ID = "openhands-selection-style"

    private val ENABLE_JS = """
        (function() {
          var id = '$STYLE_ID';
          if (!document.getElementById(id)) {
            var style = document.createElement('style');
            style.id = id;
            style.textContent = 'html, body, * {' +
              '-webkit-user-select: text !important;' +
              'user-select: text !important;' +
              '-webkit-touch-callout: default !important;' +
            '}';
            (document.head || document.documentElement).appendChild(style);
          }
          try {
            document.documentElement.style.setProperty('-webkit-user-select', 'text', 'important');
            document.documentElement.style.setProperty('user-select', 'text', 'important');
            if (document.body) {
              document.body.style.setProperty('-webkit-user-select', 'text', 'important');
              document.body.style.setProperty('user-select', 'text', 'important');
            }
            var nodes = document.querySelectorAll('*');
            for (var i = 0; i < nodes.length; i++) {
              nodes[i].style.setProperty('-webkit-user-select', 'text', 'important');
              nodes[i].style.setProperty('user-select', 'text', 'important');
              nodes[i].style.setProperty('-webkit-touch-callout', 'default', 'important');
            }
            var blocked = document.querySelectorAll('.select-none');
            for (var j = 0; j < blocked.length; j++) blocked[j].classList.remove('select-none');
            document.oncontextmenu = null;
            document.onselectstart = null;
          } catch (ignored) {}
          if (!window.__openhandsSelectionGuard) {
            ['selectstart', 'contextmenu'].forEach(function(type) {
              window.addEventListener(type, function(event) {
                event.stopPropagation();
              }, true);
            });
            window.__openhandsSelectionGuard = true;
          }
        })();
    """.trimIndent()

    fun enable(webView: WebView) {
        webView.isLongClickable = true
        webView.isFocusable = true
        webView.isFocusableInTouchMode = true
        webView.evaluateJavascript(ENABLE_JS, null)
    }
}
