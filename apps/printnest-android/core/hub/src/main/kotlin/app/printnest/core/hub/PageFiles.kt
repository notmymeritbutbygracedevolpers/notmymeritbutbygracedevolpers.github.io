package app.printnest.core.hub

import app.printnest.core.design.Bag
import app.printnest.core.design.Json
import java.io.ByteArrayOutputStream
import java.util.Base64

/** A file as the page has given it out: its kind, and its bytes. */
class PageFile(val mime: String, val bytes: ByteArray)

/** A file that the page wants to give to the user: where it is, and how the page calls it. */
data class GivenFile(val address: String, val name: String)

/**
 * Fetches a file from inside the page where the user is signed in. That is needed for files that a page puts together by
 * itself, and for portals that give out a policy as the answer to a form, which no address alone would bring again.
 */
object PageFiles {
    /**
     * Watches the page and the frames in it that belong to the same portal, and says which file the user has just asked for.
     * It remembers the form that was sent last, which is only sent again when exactly that form was answered with a file.
     * And it keeps the files that a script in the page has made, because many pages throw them away right after the tap.
     */
    const val WATCH: String = """(function () {
      var top = window, made = top.__made = top.__made || [], given = top.__given = top.__given || [];
      var watch = function (w) {
        if (!w || w.__watching) return;
        w.__watching = true;
        var doc = w.document, keep = function (f, by) {
          try {
            var d = new w.FormData(f);
            if (by && by.name) d.append(by.name, by.value);
            top.__sent = { to: f.action, post: (f.method || '').toLowerCase() === 'post', files: f.enctype === 'multipart/form-data', data: d };
          } catch (e) { top.__sent = null; }
        };
        // Web engines from before 2020 do not say which button has sent a form. It is the one that was pressed last.
        var pressed = null;
        doc.addEventListener('click', function (e) { var b = e.target && e.target.closest && e.target.closest('button,input'); pressed = b && b.form ? b : null; }, true);
        doc.addEventListener('submit', function (e) { keep(e.target, e.submitter || (pressed && pressed.form === e.target ? pressed : null)); }, true);
        var form = w.HTMLFormElement.prototype, send = form.submit;
        form.submit = function () { keep(this); return send.apply(this, arguments); };
        var make = w.URL.createObjectURL;
        w.URL.createObjectURL = function (b) {
          var u = make.apply(w.URL, arguments);
          made.push([u, b]);
          if (made.length > 4) made.shift();
          return u;
        };
        var give = function (a) {
          if (!a || !a.hasAttribute || !a.hasAttribute('download') || !/^(blob|data):/i.test(a.href)) return false;
          given.push({ address: a.href, name: a.getAttribute('download') || '' });
          return true;
        };
        doc.addEventListener('click', function (e) { if (e.target && e.target.closest && give(e.target.closest('a[download]'))) e.preventDefault(); }, true);
        var link = w.HTMLAnchorElement.prototype, click = link.click, tell = link.dispatchEvent;
        link.click = function () { if (doc.contains(this) || !give(this)) return click.apply(this, arguments); };
        link.dispatchEvent = function (e) { return e && e.type === 'click' && !doc.contains(this) && give(this) ? true : tell.apply(this, arguments); };
      };
      watch(top);
      document.querySelectorAll('iframe,frame').forEach(function (f) { try { watch(f.contentWindow); } catch (e) { } });
      return given.length ? JSON.stringify(given.shift()) : '';
    })()"""

    /** The answer of [WATCH]: the file that the page has given to the user since the last time, if there is one. */
    fun given(answer: String?): GivenFile? {
        val bag = Bag.of(plain(answer)) ?: return null
        return bag.text("address").takeIf { it.isNotEmpty() }?.let { GivenFile(it, bag.text("name")) }
    }

    /** Starts to fetch [address]. The answer is kept in the page, and [piece] reads it in parts. */
    fun hold(address: String): String = """(function () {
      window.__held = '';
      var to = ${text(address)}, s = window.__sent, plain = function (a) { try { return new URL(a, location.href).href.split('#')[0]; } catch (e) { return a; } };
      var fail = function () { window.__held = 'error'; };
      var read = function (b) {
        var r = new FileReader();
        r.onload = function () { window.__held = r.result; };
        r.onerror = fail;
        r.readAsDataURL(b);
      };
      var own = (window.__made || []).filter(function (m) { return m[0] === to; })[0];
      if (own) { try { read(own[1]); return 'made'; } catch (e) { fail(); return 'made'; } }
      var again = s && s.post && plain(s.to) === plain(to);
      var ask = { credentials: 'include' };
      if (again) { ask.method = 'POST'; ask.body = s.files ? s.data : new URLSearchParams(s.data); }
      fetch(to, ask).then(function (r) { if (!r.ok) throw new Error(r.status); return r.blob(); }).then(read).catch(fail);
      return again ? 'form' : 'link';
    })()"""

    /** How many letters are waiting. 0 means that the page is still busy, and -1 that it did not work. */
    const val LENGTH: String = "(function () { var h = window.__held || ''; return h === 'error' ? -1 : h.length; })()"

    fun piece(from: Int): String = "(function () { return (window.__held || '').substr($from, $PIECE); })()"
    const val DROP: String = "(function () { window.__held = null; return ''; })()"
    const val PIECE: Int = 400_000

    /** True for an address that holds the whole file in itself. */
    fun isWhole(address: String): Boolean = address.startsWith(DATA, ignoreCase = true)

    /** Reads `data:application/pdf;base64,...`, and lists that are written as plain text, such as `data:text/csv,Name%2CPolicy`. */
    fun read(held: String): PageFile? {
        val comma = held.indexOf(',')
        if (!isWhole(held) || comma < 0) return null
        val head = held.substring(DATA.length, comma).lowercase()
        val body = unescape(held.substring(comma + 1))
        val bytes = if (head.endsWith(";base64")) {
            try {
                Base64.getMimeDecoder().decode(body)
            } catch (_: IllegalArgumentException) {
                return null
            }
        } else body
        return PageFile(head.substringBefore(';').ifEmpty { "text/plain" }, bytes)
    }

    /** Turns `%2C` back into a comma. Everything else stays as it is, a plus sign too. */
    private fun unescape(text: String): ByteArray {
        val out = ByteArrayOutputStream(text.length)
        var at = 0
        while (at < text.length) {
            val code = if (text[at] == '%' && at + 2 < text.length) text.substring(at + 1, at + 3).toIntOrNull(HEX) else null
            if (code != null) out.write(code) else if (text[at].code < ASCII) out.write(text[at].code) else out.write(text[at].toString().toByteArray())
            at += if (code != null) 3 else 1
        }
        return out.toByteArray()
    }

    /** The text as a script writes it, so that nothing in it can become a part of the script. */
    private fun text(t: String): String = "(${Json.write(mapOf("t" to t))}).t"

    private const val DATA = "data:"
    private const val HEX = 16
    private const val ASCII = 128
}

/** Android wraps the answer of a script into quotes once more. This is the text that the script has returned. */
internal fun plain(answer: String?): String {
    val text = answer?.trim()?.takeIf { it.isNotEmpty() && it != "null" } ?: return ""
    return if (text.startsWith("\"")) Bag.of("{\"t\":$text}")?.text("t").orEmpty() else text
}
