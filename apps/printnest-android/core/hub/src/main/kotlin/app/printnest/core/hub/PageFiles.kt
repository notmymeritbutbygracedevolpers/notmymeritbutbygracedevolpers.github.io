package app.printnest.core.hub

import app.printnest.core.design.Json

/** A file as the page has given it out: its kind, and its bytes in base64. */
data class PageFile(val mime: String, val data: String)

/**
 * Fetches a file from inside the page where the user is signed in. That is needed for files that a page puts together by
 * itself, and for portals that give out a policy as the answer to a form, which no address alone would bring again.
 */
object PageFiles {
    /** Remembers the form that was sent last. It is only sent again when exactly that form was answered with a file. */
    const val WATCH: String = """(function () {
      if (window.__watching) return 'known';
      window.__watching = true;
      var keep = function (f, by) {
        try {
          var d = new FormData(f);
          if (by && by.name) d.append(by.name, by.value);
          window.__sent = { to: f.action, post: (f.method || '').toLowerCase() === 'post', files: f.enctype === 'multipart/form-data', data: d };
        } catch (e) { window.__sent = null; }
      };
      document.addEventListener('submit', function (e) { keep(e.target, e.submitter); }, true);
      var send = HTMLFormElement.prototype.submit;
      HTMLFormElement.prototype.submit = function () { keep(this); return send.apply(this, arguments); };
      return 'watching';
    })()"""

    /** Starts to fetch [address]. The answer is kept in the page, and [piece] reads it in parts. */
    fun hold(address: String): String = """(function () {
      window.__held = '';
      var to = ${text(address)}, s = window.__sent, plain = function (a) { try { return new URL(a, location.href).href.split('#')[0]; } catch (e) { return a; } };
      var again = s && s.post && plain(s.to) === plain(to);
      var ask = { credentials: 'include' };
      if (again) { ask.method = 'POST'; ask.body = s.files ? s.data : new URLSearchParams(s.data); }
      fetch(to, ask).then(function (r) { if (!r.ok) throw new Error(r.status); return r.blob(); }).then(function (b) {
        var r = new FileReader();
        r.onload = function () { window.__held = r.result; };
        r.onerror = function () { window.__held = 'error'; };
        r.readAsDataURL(b);
      }).catch(function () { window.__held = 'error'; });
      return again ? 'form' : 'link';
    })()"""

    /** How many letters are waiting. 0 means that the page is still busy, and -1 that it did not work. */
    const val LENGTH: String = "(function () { var h = window.__held || ''; return h === 'error' ? -1 : h.length; })()"

    fun piece(from: Int): String = "(function () { return (window.__held || '').substr($from, $PIECE); })()"
    const val DROP: String = "(function () { window.__held = null; return ''; })()"
    const val PIECE: Int = 400_000

    /** Reads `data:application/pdf;base64,...`. */
    fun read(held: String): PageFile? {
        val comma = held.indexOf(',')
        if (!held.startsWith("data:") || comma < 0 || !held.substring(0, comma).endsWith(";base64")) return null
        return PageFile(held.substring(5, comma).removeSuffix(";base64").substringBefore(';').lowercase(), held.substring(comma + 1))
    }

    /** The text as a script writes it, so that nothing in it can become a part of the script. */
    private fun text(t: String): String = "(${Json.write(mapOf("t" to t))}).t"
}
