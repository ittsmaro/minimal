package maro.minimal.browser

import org.json.JSONObject
import org.json.JSONTokener

/**
 * Reader mode: pull the article out of a page and read it with our own type.
 *
 * No library and no heuristics that need tuning: score the container elements by how much
 * paragraph text they hold, take the best one, and keep its headings, paragraphs, list items
 * and quotes in order. The result is the same text the page shows, without the furniture.
 */
object Reader {

    val EXTRACT = """
        (function(){
          try {
            var best = null, bestScore = 0;
            var nodes = document.querySelectorAll('article, main, [role=main], div, section');
            for (var i = 0; i < nodes.length; i++) {
              var el = nodes[i];
              var ps = el.querySelectorAll('p');
              var score = 0;
              for (var j = 0; j < ps.length; j++) score += (ps[j].innerText || '').length;
              if (score > bestScore) { bestScore = score; best = el; }
            }
            if (!best) best = document.body;
            var out = [];
            var parts = best.querySelectorAll('h1,h2,h3,p,li,blockquote');
            for (var k = 0; k < parts.length; k++) {
              var t = (parts[k].innerText || '').trim();
              if (t.length > 0) out.push(t);
            }
            return JSON.stringify({ title: document.title || '', text: out.join('\n\n') });
          } catch (e) { return JSON.stringify({ title: '', text: '' }); }
        })()
    """.trimIndent()

    /** evaluateJavascript hands back a JSON string containing our JSON string. */
    fun parse(raw: String?): Pair<String, String> {
        if (raw.isNullOrBlank() || raw == "null") return "" to ""
        return runCatching {
            val inner = JSONTokener(raw).nextValue()
            val text = when (inner) {
                is String -> inner
                is JSONObject -> inner.toString()
                else -> return "" to ""
            }
            val json = JSONObject(text)
            json.optString("title") to json.optString("text")
        }.getOrDefault("" to "")
    }
}
