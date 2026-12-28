package app.printnest.core.hub

import app.printnest.core.design.Bag

/** What the user is looking at in a portal: its tables, and the parts that repeat like cards. */
data class PageContent(val title: String, val address: String, val tables: List<List<List<String>>>, val cards: List<List<String>>)

object Pages {
    /**
     * Reads the page that is open right now, when the user asks for it. It only collects visible text. A card is the
     * smallest part that repeats and has a date in each copy.
     */
    val SCRIPT: String = """
        (function () {
          var clean = function (t) { return (t || '').replace(/\u00a0/g, ' ').replace(/[ \t]+/g, ' ').trim(); };
          var seen = function (e) { var r = e.getBoundingClientRect(), s = getComputedStyle(e); return r.width > 1 && r.height > 1 && s.visibility !== 'hidden' && s.display !== 'none'; };
          var lines = function (e) {
            var out = [], walk = document.createTreeWalker(e, 4), n;
            while ((n = walk.nextNode()) && out.length < 80) {
              var t = clean(n.nodeValue);
              if (!t || /^(SCRIPT|STYLE)$/.test(n.parentNode.nodeName) || !seen(n.parentNode)) continue;
              if (out.length && /^(\u20b9|rs\.?|inr)$/i.test(out[out.length - 1])) out[out.length - 1] += ' ' + t; else out.push(t);
            }
            return out;
          };
          var date = /\b\d{1,2}[\/. -](?:\d{1,2}|[A-Za-z]{3,9})[\/., -]+\d{2,4}\b|\b[A-Za-z]{3,9} \d{1,2},? \d{4}\b/;
          var docs = [document];
          document.querySelectorAll('iframe,frame').forEach(function (f) { try { if (f.contentDocument) docs.push(f.contentDocument); } catch (e) { } });
          var tables = [], cards = [];
          docs.forEach(function (d) {
            if (!d.body) return;
            d.querySelectorAll('table,[role=table],[role=grid]').forEach(function (t) {
              if (!seen(t) || t.querySelector('table')) return;
              var rows = [];
              t.querySelectorAll('tr,[role=row]').forEach(function (r) {
                var cells = [];
                r.querySelectorAll('th,td,[role=cell],[role=gridcell],[role=columnheader]').forEach(function (c) { cells.push(clean(c.innerText).slice(0, 160)); });
                if (cells.length > 1) rows.push(cells);
              });
              if (rows.length > 1 && rows.length < 3000) tables.push(rows);
            });
            var best = null, most = 1;
            d.querySelectorAll('div,ul,ol,section,main,tbody').forEach(function (p) {
              if (p.children.length < 2 || p.children.length > 1000) return;
              var hits = [].filter.call(p.children, function (c) { var t = c.innerText || ''; return t.length > 12 && t.length < 1500 && date.test(t) && seen(c); });
              if (hits.length > most || (hits.length === most && best && best.parent.contains(p))) { most = hits.length; best = { parent: p, hits: hits }; }
            });
            if (best && !tables.length) best.hits.forEach(function (c) { cards.push(lines(c)); });
          });
          return JSON.stringify({ title: document.title || '', address: location.href, tables: tables.slice(0, 40), cards: cards.slice(0, 1000) });
        })()
    """.trimIndent()

    /** The answer of [SCRIPT]. Android wraps it into quotes once more. */
    fun read(answer: String?): PageContent? {
        val text = answer?.trim()?.takeIf { it.isNotEmpty() && it != "null" } ?: return null
        val plain = if (text.startsWith("\"")) Bag.of("{\"t\":$text}")?.text("t").orEmpty() else text
        val bag = Bag.of(plain) ?: return null
        fun lines(v: Any?): List<String> = (v as? List<*>).orEmpty().map { it as? String ?: "" }
        return PageContent(bag.text("title"), bag.text("address"), bag.list("tables").map { t -> (t as? List<*>).orEmpty().map { lines(it) } }, bag.list("cards").map { lines(it) })
    }

    /** All policies on the page, each of them once. */
    fun policies(page: PageContent): List<Found> {
        val insurer = Portals.of(page.address)?.insurer.orEmpty()
        val found = page.tables.flatMap { ListReader.table(it, insurer) }.ifEmpty { ListReader.cards(page.cards, insurer) }
        return found.distinctBy { f -> f.number.ifEmpty { f.vehicle }.ifEmpty { f.name } to f.end }
    }
}
